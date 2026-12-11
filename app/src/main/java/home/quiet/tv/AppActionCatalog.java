package home.quiet.tv;

/** Canonical order, labels and glyphs for the six app-management actions. */
final class AppActionCatalog {
    enum Action {BOOT,COVER,RENAME,VISIBILITY,ENABLED,INSTALL}

    static final Action[] ORDER=Action.values();

    private AppActionCatalog(){}

    static String glyph(Action action){
        switch(action){
            case BOOT:return "boot-direct";
            case COVER:return "image";
            case RENAME:return "pencil-line";
            case VISIBILITY:return "eye-off";
            case ENABLED:return "circle-pause";
            case INSTALL:return "trash";
            default:throw new AssertionError(action);
        }
    }

    static String bootLabel(boolean selected){
        return selected?"关闭开机自启":"设为开机自启";
    }

    static String visibilityLabel(boolean hidden){
        return hidden?"恢复显示":"隐藏应用";
    }

    static String enabledLabel(boolean disabled){
        return disabled?"禁用":"重新启用";
    }

    static String installLabel(boolean installed){
        return installed?"卸载应用":"恢复安装";
    }
}
