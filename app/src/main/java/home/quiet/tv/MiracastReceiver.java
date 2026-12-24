package home.quiet.tv;

import android.content.ComponentName;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import androidx.core.content.ContextCompat;
import home.quiet.tv.core.QuietExecutors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Uses the TV's exported cast manager to keep Miracast discovery running without its scan page. */
final class MiracastReceiver {
    private static final String PREFS="miracast-receiver",ENABLED="enabled";
    private static final ComponentName MANAGER=new ComponentName(
            "com.xiaomi.mitv.smartshare",
            "com.xiaomi.mitv.smartshare.castmanger.CastManagerService");
    private static final String ACTION="com.xiaomi.mitv.smartshare.castmanger.action.CastManagerService";
    private static final String DESCRIPTOR="com.xiaomi.mitv.smartshare.castmanager.ICastManagerInterface";
    private static final int NOTIFY_SPECIAL_COMMAND=7;
    private static final long TIMEOUT_SECONDS=4;
    private static final long RECONCILE_DELAY_MS=1500, RECONCILE_RETRY_MS=4000, NETWORK_SETTLE_MS=1000;
    private static final int RECONCILE_MAX_ATTEMPTS=3;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER=QuietExecutors.backgroundSerial("quiet-miracast",15);
    private static final Object INIT_LOCK=new Object();
    private static Context APP;
    private static boolean initialized, homeVisible, discoveryRunning, monitoring, networkPaused;
    private static volatile boolean connectionActive, networkValidated, p2pEnabled=true;
    private static int autoAttempts, policyAttempts;
    private static boolean reconcileInFlight, policyInFlight;
    private static final Runnable RECONCILE=MiracastReceiver::reconcile;
    private static final Runnable NETWORK_POLICY=MiracastReceiver::applyNetworkPolicy;
    private static final BroadcastReceiver P2P=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String action=intent.getAction();
            if(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION.equals(action)){
                monitoring=true;
                int state=intent.getIntExtra(WifiP2pManager.EXTRA_DISCOVERY_STATE,0);
                if(state==WifiP2pManager.WIFI_P2P_DISCOVERY_STARTED){
                    discoveryRunning=true;autoAttempts=0;
                    MAIN.removeCallbacks(RECONCILE);
                    if(!networkValidated&&!connectionActive)scheduleNetworkPolicy();
                }else if(state==WifiP2pManager.WIFI_P2P_DISCOVERY_STOPPED){
                    discoveryRunning=false;autoAttempts=0;
                    scheduleReconcile();
                }
                return;
            }
            if(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(action)){
                WifiP2pInfo info=intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO);
                connectionActive=info!=null&&info.groupFormed;
                if(connectionActive){
                    MAIN.removeCallbacks(RECONCILE);MAIN.removeCallbacks(NETWORK_POLICY);
                }else{
                    autoAttempts=0;policyAttempts=0;scheduleNetworkPolicy();
                }
                return;
            }
            if(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION.equals(action)){
                int state=intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE,-1);
                p2pEnabled=state==WifiP2pManager.WIFI_P2P_STATE_ENABLED;
                if(p2pEnabled){
                    autoAttempts=0;scheduleNetworkPolicy();
                }else{
                    MAIN.removeCallbacks(RECONCILE);MAIN.removeCallbacks(NETWORK_POLICY);
                }
            }
        }
    };

    interface Callback{void complete(boolean success,String message);}
    static final class Result{
        final boolean success;final String message;
        Result(boolean success,String message){this.success=success;this.message=message;}
    }

    private MiracastReceiver(){}

    static void init(Context context){
        Context app=context.getApplicationContext();
        synchronized(INIT_LOCK){
            if(initialized)return;
            initialized=true;APP=app;
        }
        IntentFilter filter=new IntentFilter();
        filter.addAction(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION);
        filter.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
        filter.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
        ContextCompat.registerReceiver(app,P2P,filter,ContextCompat.RECEIVER_NOT_EXPORTED);
        initNetwork(app);
    }

    private static void initNetwork(Context context){
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.LOLLIPOP){networkValidated=true;return;}
        try{
            NetworkMonitor.start(context);
        }catch(RuntimeException unavailable){
            networkValidated=true;
        }
    }

    private static final class NetworkMonitor{
        private static final java.util.Set<android.net.Network> VALIDATED=new java.util.HashSet<>();

        static void start(Context context){
            android.net.ConnectivityManager connectivity=(android.net.ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if(connectivity==null){networkValidated=true;return;}
            for(android.net.Network network:connectivity.getAllNetworks()){
                if(validated(connectivity.getNetworkCapabilities(network)))VALIDATED.add(network);
            }
            networkValidated=!VALIDATED.isEmpty();
            android.net.NetworkRequest request=new android.net.NetworkRequest.Builder()
                    .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            connectivity.registerNetworkCallback(request,new android.net.ConnectivityManager.NetworkCallback(){
                @Override public void onCapabilitiesChanged(android.net.Network network,android.net.NetworkCapabilities capabilities){
                    MAIN.post(()->update(network,capabilities));
                }
                @Override public void onLost(android.net.Network network){
                    MAIN.post(()->lose(network));
                }
            });
        }

        private static boolean validated(android.net.NetworkCapabilities capabilities){
            if(capabilities==null||!capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET))return false;
            return Build.VERSION.SDK_INT<Build.VERSION_CODES.M
                    ||capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }

        private static void update(android.net.Network network,android.net.NetworkCapabilities capabilities){
            boolean ready=validated(capabilities);
            boolean changed=ready?VALIDATED.add(network):VALIDATED.remove(network);
            if(!changed)return;
            networkValidated=!VALIDATED.isEmpty();
            networkStateChanged();
        }

        private static void lose(android.net.Network network){
            if(!VALIDATED.remove(network))return;
            networkValidated=!VALIDATED.isEmpty();
            networkStateChanged();
        }
    }

    static void setHomeVisible(Context context,boolean visible){
        init(context);
        MAIN.post(()->{
            homeVisible=visible;
            if(visible&&enabled(context)){autoAttempts=0;scheduleReconcile();}
            else if(!visible)MAIN.removeCallbacks(RECONCILE);
        });
    }

    static boolean enabled(Context context){
        return context.getSharedPreferences(PREFS,0).getBoolean(ENABLED,false);
    }

    static boolean supported(Context context){
        try{context.getPackageManager().getServiceInfo(MANAGER,0);return true;}
        catch(android.content.pm.PackageManager.NameNotFoundException missing){return false;}
    }

    static void restore(Context context){
        init(context);
        if(enabled(context))setEnabledAsync(context,true,null);
    }

    static void setEnabledAsync(Context context,boolean enabled,Callback callback){
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            Result result=setEnabled(app,enabled);
            if(callback!=null)MAIN.post(()->callback.complete(result.success,result.message));
        });
    }

    static Result setEnabled(Context context,boolean enabled){
        if(!supported(context)){
            if(!enabled){
                boolean saved=preferences(context).edit().putBoolean(ENABLED,false).commit();
                return new Result(saved,saved?"":"无线镜像设置未保存");
            }
            return new Result(false,"当前电视没有可用的安卓无线镜像服务");
        }
        boolean commandSent=enabled&&networkValidated&&!connectionActive&&p2pEnabled;
        Result result=commandSent||!enabled?command(context,enabled):new Result(true,"");
        if(!result.success)return result;
        boolean saved=preferences(context).edit().putBoolean(ENABLED,enabled).commit();
        if(!saved)return new Result(false,"无线镜像设置未保存");
        MAIN.post(()->{
            autoAttempts=0;policyAttempts=0;
            if(!enabled){
                discoveryRunning=false;
                networkPaused=false;
                MAIN.removeCallbacks(RECONCILE);MAIN.removeCallbacks(NETWORK_POLICY);
            }else if(commandSent){
                discoveryRunning=true;networkPaused=false;
                MAIN.removeCallbacks(RECONCILE);
            }else{
                scheduleNetworkPolicy();
            }
        });
        return result;
    }

    private static SharedPreferences preferences(Context context){
        return context.getApplicationContext().getSharedPreferences(PREFS,0);
    }

    private static Result command(Context context,boolean enabled){
        Context app=context.getApplicationContext();
        CountDownLatch done=new CountDownLatch(1);
        AtomicBoolean settled=new AtomicBoolean();
        boolean[] success={false};
        String[] message={"系统安卓无线镜像服务没有响应"};
        Runnable[] timeout=new Runnable[1];
        ServiceConnection[] holder=new ServiceConnection[1];
        holder[0]=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName name,IBinder binder){
                finish(app,holder[0],timeout[0],settled,done,() -> {
                    Parcel data=Parcel.obtain(),reply=Parcel.obtain();
                    try{
                        data.writeInterfaceToken(DESCRIPTOR);
                        data.writeString("miracast");
                        data.writeString(enabled?"notifyStartScanCodeCast":"notifyStopScanCodeCast");
                        data.writeString("");
                        if(!binder.transact(NOTIFY_SPECIAL_COMMAND,data,reply,0)){
                            message[0]="系统安卓无线镜像服务暂不可用";return;
                        }
                        reply.readException();
                        success[0]=true;
                        message[0]="";
                    }catch(RuntimeException|android.os.RemoteException failure){
                        message[0]="系统安卓无线镜像服务暂不可用";
                    }finally{
                        reply.recycle();data.recycle();
                    }
                });
            }
            @Override public void onServiceDisconnected(ComponentName name){
                if(settled.compareAndSet(false,true)){
                    MAIN.removeCallbacks(timeout[0]);message[0]="系统安卓无线镜像服务已断开";unbind(app,holder[0]);done.countDown();
                }
            }
        };
        timeout[0]=()->{
            if(settled.compareAndSet(false,true)){
                unbind(app,holder[0]);done.countDown();
            }
        };
        MAIN.postDelayed(timeout[0],TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
        try{
            if(!app.bindService(new Intent(ACTION).setComponent(MANAGER),holder[0],Context.BIND_AUTO_CREATE)){
                MAIN.removeCallbacks(timeout[0]);
                return new Result(false,"系统安卓无线镜像服务暂不可用");
            }
            if(!done.await(TIMEOUT_SECONDS+1,TimeUnit.SECONDS))return new Result(false,"系统安卓无线镜像服务没有响应");
        }catch(RuntimeException failure){
            MAIN.removeCallbacks(timeout[0]);
            return new Result(false,"系统安卓无线镜像服务暂不可用");
        }catch(InterruptedException failure){
            Thread.currentThread().interrupt();
            return new Result(false,"操作已中断");
        }
        return new Result(success[0],message[0]);
    }

    private static void finish(Context context,ServiceConnection connection,Runnable timeout,AtomicBoolean settled,CountDownLatch done,Runnable command){
        if(!settled.compareAndSet(false,true))return;
        MAIN.removeCallbacks(timeout);
        try{command.run();}finally{unbind(context,connection);done.countDown();}
    }

    private static void unbind(Context context,ServiceConnection connection){
        try{context.unbindService(connection);}catch(RuntimeException ignored){}
    }

    private static void scheduleReconcile(){
        scheduleReconcile(RECONCILE_DELAY_MS);
    }

    private static void scheduleReconcile(long delay){
        MAIN.removeCallbacks(RECONCILE);
        if(APP==null||!homeVisible||connectionActive||!p2pEnabled||!networkValidated||!enabled(APP))return;
        MAIN.postDelayed(RECONCILE,delay);
    }

    private static void networkStateChanged(){
        autoAttempts=0;policyAttempts=0;
        MAIN.removeCallbacks(RECONCILE);MAIN.removeCallbacks(NETWORK_POLICY);
        MAIN.postDelayed(NETWORK_POLICY,NETWORK_SETTLE_MS);
    }

    private static void scheduleNetworkPolicy(){
        MAIN.removeCallbacks(NETWORK_POLICY);
        MAIN.postDelayed(NETWORK_POLICY,NETWORK_SETTLE_MS);
    }

    private static void applyNetworkPolicy(){
        Context context=APP;
        if(context==null||!enabled(context)||connectionActive||!p2pEnabled)return;
        if(!networkValidated){
            if(!networkPaused&&!policyInFlight)runNetworkPolicy(false);
            return;
        }
        if(!policyInFlight&&(networkPaused||!monitoring||!discoveryRunning))runNetworkPolicy(true);
    }

    private static void runNetworkPolicy(boolean enable){
        Context context=APP;
        if(context==null||policyInFlight||policyAttempts>=RECONCILE_MAX_ATTEMPTS)return;
        policyInFlight=true;
        policyAttempts++;
        WORKER.execute(()->{
            boolean needed=enable
                    ?enabled(context)&&networkValidated&&!connectionActive&&p2pEnabled
                    :enabled(context)&&!networkValidated&&!connectionActive&&p2pEnabled;
            Result result=needed?command(context,enable):new Result(true,"");
            MAIN.post(()->{
                policyInFlight=false;
                if(!needed)return;
                if(result.success){
                    policyAttempts=0;
                    autoAttempts=0;
                    discoveryRunning=enable;
                    networkPaused=!enable;
                    if(enable)MAIN.removeCallbacks(RECONCILE);
                }else if(policyAttempts<RECONCILE_MAX_ATTEMPTS){
                    MAIN.postDelayed(NETWORK_POLICY,RECONCILE_RETRY_MS);
                }
            });
        });
    }

    private static void reconcile(){
        Context context=APP;
        if(context==null||!homeVisible||connectionActive||!p2pEnabled||!networkValidated||!enabled(context))return;
        if(monitoring&&discoveryRunning)return;
        if(reconcileInFlight||autoAttempts>=RECONCILE_MAX_ATTEMPTS)return;
        reconcileInFlight=true;
        autoAttempts++;
        setEnabledAsync(context,true,(success,failure)->{
            reconcileInFlight=false;
            if(success)autoAttempts=0;
            else if(autoAttempts<RECONCILE_MAX_ATTEMPTS)scheduleReconcile(RECONCILE_RETRY_MS);
        });
    }
}
