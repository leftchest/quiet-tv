package home.quiet.components;

/** Shared source order for application updates and optional components. */
public final class DownloadSources {
    // Fastest working mirrors first; "" is the last entry so direct GitHub stays the network fallback.
    private static final String[] HOSTS={"gh-proxy.com","gh-proxy.org","ghfast.top","ghproxy.net","v4.gh-proxy.org"};
    private DownloadSources(){}
    public static String[] values(){return prefixes(0);}
    public static String[] media(){return prefixes(1);}
    private static String[] prefixes(int offset){
        String[] result=new String[HOSTS.length+1];
        for(int n=0;n<HOSTS.length;n++)result[n]="https://"+HOSTS[(n+offset)%HOSTS.length]+"/";
        result[HOSTS.length]="";
        return result;
    }
    public static boolean mirror(String host){for(String root:HOSTS)if(host.equals(root)||host.endsWith("."+root))return true;return false;}
    private static final String RELEASE="https://github.com/BeatsAD/quiet-tv-components/releases/download/";
    private static final String MEDIA="https://raw.githubusercontent.com/BeatsAD/quiet-tv-components/main/";
    private static final String OFFLINE="https://raw.githubusercontent.com/leftchest/quiet-tv/main/components/offline/online-media/";
    // Only files committed under components/offline/online-media. A missing backup must not cost a request.
    private static final String[] BACKUPS={
        "weather-v2.0.0-components.json",
        "QuietTV_tv_weather_2.0.0.zip",
        "weather-static-v1.1.0-components.json",
        "QuietTV_tv_weather-static_1.1.0.zip",
        "weather-static-feed.json",
        "desktop-media.json",
        "QuietTV_ambience_3497e80a97620852.zip",
        "QuietTV_holiday_b6ae61f8d24ee34e.zip",
        "QuietTV_holiday_f2548f67361c49b3.zip",
        "QuietTV_saver-holiday_46d6addee1c9f843.zip",
        "QuietTV_previews_9ddfd17a404f7131.zip",
        "QuietTV_rest_e6ffd6b9be7f424d.zip"};
    /** This project's committed copy of an upstream release file, or "" when it is not backed up. */
    public static String backup(String origin){
        String path=origin.startsWith(RELEASE)?origin.substring(RELEASE.length())
            :origin.equals("https://raw.githubusercontent.com/BeatsAD/quiet-tv-components/main/feeds/weather-static.json")
            ?"weather-static-feed.json":"";
        if(path.equals("weather-v2.0.0/QuietTV_components.json"))path="weather-v2.0.0-components.json";
        else if(path.equals("weather-v2.0.0/QuietTV_tv_weather_2.0.0.zip"))path="QuietTV_tv_weather_2.0.0.zip";
        else if(path.equals("weather-static-v1.1.0/QuietTV_components.json"))path="weather-static-v1.1.0-components.json";
        else if(path.equals("weather-static-v1.1.0/QuietTV_tv_weather-static_1.1.0.zip"))path="QuietTV_tv_weather-static_1.1.0.zip";
        if(path.isEmpty()&&origin.startsWith(MEDIA)){
            String name=origin.substring(MEDIA.length());
            path=name.equals("feeds/desktop-media.json")?"desktop-media.json"
                :name.startsWith("media/")?name.substring(6):"";
        }
        for(String name:BACKUPS)if(name.equals(path))return OFFLINE+path;
        return "";
    }
}
