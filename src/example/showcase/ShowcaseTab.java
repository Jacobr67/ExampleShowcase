package example.showcase;

import edenmod.api.ModApi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * An own top-level "Showcase" tab in the build menu, with our two sections in it.
 *
 * How the game's build menu works: it is ONE scrolling list of elements (net.osaris.alchemist.b.f). Tab rows
 * (kind dp == 11, tab index dq) and section headers (kind 12) are followed by their pieces. The tab bar at the top
 * (net.osaris.alchemist.i.fi.a, entries with a label and a code 10..18) scrolls the list to the tab row whose index
 * is code - 10. The game has 6 tabs (index 0..5).
 *
 * What the loader does: adds our menu.json sections (with insertBefore "Blocks" they land in the Foundations tab).
 * What this class does (onBuildMenu): moves those sections, unchanged, under a new tab row "Showcase" (index 7) and,
 * every frame (onFrame), makes sure the tab bar has a "Showcase" button (code 17). Only the menu changes; pieces,
 * descriptors and uids are untouched, so saves are not affected.
 *
 * Index 7, not 6: the Perimeter mod uses index 6 and only adds its button while the bar has exactly 6 buttons.
 * To share the bar, this class steps aside (removes its button for a frame) whenever the Perimeter tab exists
 * but its button is missing, and adds its own button after it.
 *
 * Live switching (F8): the loader rebuilds its part of the menu WITHOUT calling onBuildMenu. About once a second
 * frame() checks the menu and moves our sections again, or drops the empty tab.
 */
final class ShowcaseTab {
    static final String TAB = "Showcase";
    static final int TAB_INDEX = 7;                  // the game's tab arrays hold 10 entries (codes 10..18)
    static final String PREFIX = "Showcase: ";       // menu.json section titles start with this; shown without it
    static final List<String> SECTIONS = Arrays.asList(PREFIX + "Basics", PREFIX + "Interactive");
    private static final String PERIMETER_TAB = "Perimeter";
    private static final int PERIMETER_CODE = 16;

    private static volatile boolean tabReady;
    private static boolean perimeterTab;
    private static int frames, errors;

    private ShowcaseTab() {}

    private static boolean isTab(Object o) { return o instanceof net.osaris.alchemist.b.f && ((net.osaris.alchemist.b.f) o).dp == 11; }
    private static boolean isHeader(Object o) { return o instanceof net.osaris.alchemist.b.f && ((net.osaris.alchemist.b.f) o).dp == 12; }
    private static String title(Object o) { return ((net.osaris.alchemist.b.f) o).ev; }

    /** onBuildMenu: move our sections under our own tab row */
    static void move(List<Object> menu) {
        try {
            menu.removeIf(o -> isTab(o) && TAB.equals(title(o)));       // an old tab row of ours
            tabReady = false;
            List<Object> block = new ArrayList<>();
            int pieces = 0;
            for (String section : SECTIONS) {
                int i = 0;
                while (i < menu.size() && !(isHeader(menu.get(i)) && section.equalsIgnoreCase(title(menu.get(i))))) i++;
                if (i >= menu.size()) continue;                            // not there (e.g. mod switched off)
                int end = i + 1;
                while (end < menu.size() && !isHeader(menu.get(end)) && !isTab(menu.get(end))) end++;
                List<Object> sec = new ArrayList<>(menu.subList(i, end));
                menu.subList(i, end).clear();
                net.osaris.alchemist.b.f h = (net.osaris.alchemist.b.f) sec.get(0);
                h.ev = h.ev.substring(PREFIX.length());                    // "Showcase: Basics" -> "Basics"
                pieces += sec.size() - 1;
                block.addAll(sec);
            }
            if (block.isEmpty()) return;
            java.lang.reflect.Constructor<net.osaris.alchemist.b.f> ctor =
                    net.osaris.alchemist.b.f.class.getDeclaredConstructor(String.class, int.class);   // tab row: (title, tab index)
            ctor.setAccessible(true);
            block.add(0, ctor.newInstance(TAB, TAB_INDEX));
            int at = menu.size();                                          // at the end, before any later tab
            for (int i = 0; i < menu.size(); i++) {
                if (isTab(menu.get(i)) && ((net.osaris.alchemist.b.f) menu.get(i)).dq >= TAB_INDEX) { at = i; break; }
            }
            menu.addAll(at, block);
            tabReady = true;
            ModApi.log(ShowcaseMod.ID, "build menu: own tab '" + TAB + "' with " + (block.size() - 1 - pieces) + " sections and " + pieces + " pieces");
        } catch (Throwable t) {
            ModApi.warn(ShowcaseMod.ID, "could not create the Showcase tab (sections stay under Foundations): " + t);
        }
    }

    /** onFrame */
    static void frame() {
        if (errors > 3) return;
        try {
            if (++frames % 60 == 0) check();
            tabBar();
        } catch (Throwable t) {
            if (errors++ < 3) ModApi.warn(ShowcaseMod.ID, "tab: " + t);
        }
    }

    /** about once a second: re-apply after a live F8 switch, drop an empty tab, look for the Perimeter tab */
    private static void check() {
        java.util.ArrayList<net.osaris.alchemist.b.f> menu = net.osaris.alchemist.b.f.cH;
        if (menu == null || menu.isEmpty()) return;
        int tab = -1, loose = -1;
        boolean per = false;
        for (int i = 0; i < menu.size(); i++) {
            net.osaris.alchemist.b.f o = menu.get(i);
            if (o == null) continue;
            if (isTab(o) && TAB.equals(o.ev)) tab = i;
            if (isTab(o) && PERIMETER_TAB.equals(o.ev)) per = true;
            if (loose < 0 && isHeader(o) && o.ev != null && o.ev.startsWith(PREFIX)) loose = i;
        }
        perimeterTab = per;
        if (loose >= 0) { @SuppressWarnings("unchecked") List<Object> l = (List<Object>) (List<?>) menu; move(l); }
        else if (tab >= 0 && (tab + 1 >= menu.size() || !isHeader(menu.get(tab + 1)))) { menu.remove(tab); tabReady = false; }
    }

    private static int indexOf(java.util.ArrayList<net.osaris.alchemist.i.fj> bar, int code) {
        for (int i = 0; i < bar.size(); i++) if (bar.get(i) != null && bar.get(i).c == code) return i;
        return -1;
    }

    /** keeps our button in the build menu's tab bar (only while the bar is the normal build bar) */
    private static void tabBar() {
        java.util.ArrayList<net.osaris.alchemist.i.fj> bar = net.osaris.alchemist.i.fi.a;
        if (bar == null || net.osaris.alchemist.i.fi.k != net.osaris.alchemist.i.fi.l) return;
        int code = 10 + TAB_INDEX;
        int mine = indexOf(bar, code);
        boolean per = indexOf(bar, PERIMETER_CODE) >= 0;
        boolean stepAside = !tabReady
                || (perimeterTab && !per)                                  // let Perimeter add its button first
                || (!perimeterTab && per && bar.size() == 8);             // let Perimeter remove its button
        if (stepAside) { if (mine >= 0) bar.remove(mine); return; }
        if (mine < 0 && bar.size() >= 6) net.osaris.alchemist.i.fi.a(TAB, null, code);
    }
}
