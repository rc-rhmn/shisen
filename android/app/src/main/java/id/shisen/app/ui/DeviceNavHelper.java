package id.shisen.app.ui;

import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import id.shisen.app.ui.home.MainActivity;
import id.shisen.app.util.AnimeThemeManager;

/**
 * Helper bersama untuk navigasi Mobile & Android TV (rail, menu tab, dan pewarnaan ikon).
 */
final class DeviceNavHelper {

    static final MainActivity.MainTab[] ALL_MENU_TABS = {
            MainActivity.MainTab.MUSIM, MainActivity.MainTab.AIRING, MainActivity.MainTab.JADWAL,
            MainActivity.MainTab.RIWAYAT, MainActivity.MainTab.FAVORIT, MainActivity.MainTab.KATALOG,
            MainActivity.MainTab.GENRE, MainActivity.MainTab.PENGATURAN
    };

    private DeviceNavHelper() {}

    static View[] getMenuItems(MainActivity host) {
        return new View[]{
                host.menuItemMusim, host.menuItemAiring, host.menuItemJadwal,
                host.menuItemRiwayat, host.menuItemFavorit, host.menuItemKatalog, host.menuItemGenre,
                host.menuItemSettings
        };
    }

    static TextView[] getMenuTitles(MainActivity host) {
        return new TextView[]{
                host.tvMenuMusim, host.tvMenuAiring, host.tvMenuJadwal,
                host.tvMenuRiwayat, host.tvMenuFavorit, host.tvMenuKatalog, host.tvMenuGenre,
                host.tvMenuSettings
        };
    }

    static boolean isMenuTabActive(MainActivity host, MainActivity.MainTab itemTab, MainActivity.MainTab currentTab) {
        if (host.isTokusatsuMode()) {
            MainActivity.TokuTab tokuTab = host.getCurrentTokuTab();
            return (tokuTab == MainActivity.TokuTab.RIWAYAT && itemTab == MainActivity.MainTab.RIWAYAT)
                    || (tokuTab == MainActivity.TokuTab.FAVORIT && itemTab == MainActivity.MainTab.FAVORIT)
                    || (tokuTab == MainActivity.TokuTab.KATALOG && itemTab == MainActivity.MainTab.KATALOG)
                    || (tokuTab == MainActivity.TokuTab.PENGATURAN && itemTab == MainActivity.MainTab.PENGATURAN);
        }
        return itemTab == currentTab;
    }

    static void setAnimeOnlyMenuVisibility(MainActivity host, boolean isToku) {
        int animeOnlyVis = isToku ? View.GONE : View.VISIBLE;
        if (host.menuItemMusim != null) host.menuItemMusim.setVisibility(animeOnlyVis);
        if (host.menuItemAiring != null) host.menuItemAiring.setVisibility(animeOnlyVis);
        if (host.menuItemJadwal != null) host.menuItemJadwal.setVisibility(animeOnlyVis);
        if (host.menuItemGenre != null) host.menuItemGenre.setVisibility(animeOnlyVis);
    }

    static void applySideRailTheme(MainActivity host, View sideRail, View divider) {
        if (sideRail != null) {
            AnimeThemeManager.applyBackgroundPreservingPadding(
                    sideRail,
                    AnimeThemeManager.createSaoSideRailDrawable(host));
        }
        if (divider != null) {
            divider.setBackgroundColor(AnimeThemeManager.getBottomDockDividerColor(host));
        }
    }

    static ImageView tintFirstIcon(View item, int color) {
        if (!(item instanceof ViewGroup)) return null;
        ViewGroup vg = (ViewGroup) item;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof ImageView) {
                ImageView iv = (ImageView) child;
                iv.setImageTintList(ColorStateList.valueOf(color));
                return iv;
            }
        }
        return null;
    }
}
