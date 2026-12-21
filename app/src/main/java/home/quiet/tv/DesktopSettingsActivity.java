package home.quiet.tv;

/** The public desktop-settings entry opens the unified settings window. */
public final class DesktopSettingsActivity extends AppManagementActivity {
    @Override int initialPage(){
        if(getIntent().hasExtra("management-page"))return super.initialPage();
        return SettingsPages.DESKTOP;
    }
}
