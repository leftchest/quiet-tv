package home.quiet.tv;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

/** Owns the one foreground startup-app attempt and its optional network wait. */
final class HomeBootLauncher {
    interface Host {
        Activity activity();
        boolean canLaunch();
        boolean homeReadyDrawn();
        void openSavedHdmi(boolean automatic);
        void launchStartupApp(String packageName);
        String tr(String zh,String en);
        void hideFeedback();
    }

    private final Host host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private BootAppStore.Pending pending;
    private String pendingLabel="";
    private boolean waitingReady,settling;
    private final Runnable tick=this::advance;
    private final Runnable readyFallback=()->{waitingReady=false;launch(true);};

    HomeBootLauncher(Host host){this.host=host;}

    boolean scheduled(){return pending!=null||waitingReady;}

    void launch(){launch(false);}

    private void launch(boolean readyElapsed){
        if(SystemEntryMaintenance.pending()||SourcePairing.existing()!=null&&SourcePairing.existing().pending())return;
        BootAppStore store=new BootAppStore(host.activity());
        if(!store.enabled()){clear(true);return;}
        long started=SystemClock.uptimeMillis();
        if(!host.canLaunch())return;
        if(pending!=null){
            if(!store.appBoot()||!pending.target.equals(store.target())){clear(true);}
            else{onNetworkChanged();return;}
        }
        BootAppStore.Pending next=store.peek();
        if(next.empty()){
            String pkg=store.consume();
            DiagnosticLog.info("home.autostart.check","elapsedMs="+(SystemClock.uptimeMillis()-started)+" consumed="+!pkg.isEmpty());
            if(pkg.isEmpty())return;
            if(BootAppStore.HDMI.equals(pkg)){host.openSavedHdmi(true);return;}
            host.launchStartupApp(pkg);
            return;
        }
        if(next.cover||BootAppStore.HDMI.equals(next.target)){
            String pkg=store.consume();
            DiagnosticLog.info("home.autostart.check","elapsedMs="+(SystemClock.uptimeMillis()-started)+" consumed="+!pkg.isEmpty()+" cover="+next.cover);
            if(pkg.isEmpty())return;
            if(BootAppStore.HDMI.equals(pkg)){host.openSavedHdmi(true);return;}
            host.launchStartupApp(pkg);
            return;
        }
        if(store.launchIntent(next.target)==null){
            String pkg=store.consume();
            if(!pkg.isEmpty())host.launchStartupApp(pkg);
            return;
        }
        if(!host.homeReadyDrawn()&&!readyElapsed){
            if(!waitingReady){
                waitingReady=true;
                main.removeCallbacks(readyFallback);
                main.postDelayed(readyFallback,1200);
            }
            return;
        }
        waitingReady=false;main.removeCallbacks(readyFallback);
        startSchedule(next,store.label());
    }

    private void startSchedule(BootAppStore.Pending next,String label){
        pending=next;pendingLabel=label;settling=false;
        if(!BootAppStore.networkReady(host.activity())){
            DiagnosticLog.info("home.autostart.wait","phase=network target="+next.target);
            OperationFeedback.get(host.activity()).show(OperationFeedback.Kind.PROGRESS,
                host.tr("等待网络后打开 "+label+"  按返回取消","Waiting for network to open "+label+"  Press Back to cancel"));
            main.removeCallbacks(tick);
            main.postDelayed(tick,BootAppStore.NETWORK_WAIT_TIMEOUT_MS);
            return;
        }
        dispatchDeferred("network_ready");
    }

    void onNetworkChanged(){
        if(pending==null||settling)return;
        if(!host.canLaunch())return;
        if(!BootAppStore.networkReady(host.activity()))return;
        settling=true;
        main.removeCallbacks(tick);
        DiagnosticLog.info("home.autostart.wait","phase=network_ready target="+pending.target+" settleMs="+BootAppStore.NETWORK_SETTLE_MS);
        OperationFeedback.get(host.activity()).show(OperationFeedback.Kind.PROGRESS,
            host.tr("网络已连接  即将打开 "+pendingLabel+"  按返回取消","Network connected  Opening "+pendingLabel+"  Press Back to cancel"));
        main.postDelayed(tick,BootAppStore.NETWORK_SETTLE_MS);
    }

    private void advance(){
        if(pending==null)return;
        if(!host.canLaunch()){clear(false);return;}
        if(settling){dispatchDeferred("network_settled");return;}
        boolean connected=BootAppStore.networkReady(host.activity());
        DiagnosticLog.info("home.autostart.wait","phase=network_timeout connected="+connected+" target="+pending.target);
        dispatchDeferred("network_timeout");
    }

    private void dispatchDeferred(String reason){
        BootAppStore.Pending scheduled=pending;
        clear(true);
        if(scheduled==null)return;
        BootAppStore store=new BootAppStore(host.activity());
        String pkg=store.consumeDeferred(scheduled.target,scheduled.reboot,scheduled.wakeGeneration);
        DiagnosticLog.info("home.autostart.check","deferred=true reason="+reason+" consumed="+!pkg.isEmpty());
        if(!pkg.isEmpty())host.launchStartupApp(pkg);
    }

    boolean cancelByUser(String reason){
        if(!scheduled())return false;
        clear(true);
        new BootAppStore(host.activity()).cancelPending(reason);
        OperationFeedback.get(host.activity()).show(OperationFeedback.Kind.INFO,host.tr("已取消本次自启","Startup app cancelled"));
        return true;
    }

    void clear(boolean hideFeedback){
        boolean active=pending!=null;
        waitingReady=false;pending=null;pendingLabel="";settling=false;
        main.removeCallbacks(tick);main.removeCallbacks(readyFallback);
        if(hideFeedback&&active)host.hideFeedback();
    }
}
