package com.pocketbros.runtime;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java manager for Battle Brothers {@code data/} archives (stock DLC packs + user mods).
 */
public final class ModManager {

    public static final String MOBILE_UI_MOD_NAME = "data_pocketbros.dat";

    private static final Set<String> STOCK_DATS = new HashSet<>(Arrays.asList(
            "data_001.dat", "data_002.dat", "data_003.dat", "data_004.dat", "data_005.dat",
            "data_006.dat", "data_007.dat", "data_008.dat", "data_009.dat", "data_010.dat"
    ));

    public static final class ModEntry {
        public final String displayName;
        public final File file;
        public final boolean enabled;
        public final long sizeBytes;

        public ModEntry(String displayName, File file, boolean enabled, long sizeBytes) {
            this.displayName = displayName;
            this.file = file;
            this.enabled = enabled;
            this.sizeBytes = sizeBytes;
        }
    }

    private ModManager() {}

    public static boolean isStockArchive(String name) {
        return name != null && STOCK_DATS.contains(name.toLowerCase());
    }

    public static int countStockDats(File gameDir) {
        File dataDir = new File(gameDir, "data");
        File[] files = dataDir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File f : files) {
            if (f.isFile() && isStockArchive(f.getName())) count++;
        }
        return count;
    }

    public static boolean isGameInstalled(File gameDir) {
        File exe = new File(gameDir, "win32/BattleBrothers.exe");
        File base = new File(gameDir, "data/data_001.dat");
        return exe.isFile() && base.isFile();
    }

    public static List<ModEntry> listUserMods(File gameDir) {
        File dataDir = new File(gameDir, "data");
        File[] files = dataDir.listFiles();
        if (files == null) return Collections.emptyList();
        List<ModEntry> list = new ArrayList<>();
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName();
            if (isStockArchive(n) || MOBILE_UI_MOD_NAME.equalsIgnoreCase(n)
                    || (MOBILE_UI_MOD_NAME + ".disabled").equalsIgnoreCase(n)) {
                continue;
            }
            String lower = n.toLowerCase();
            if (lower.endsWith(".zip") || lower.endsWith(".dat")) {
                list.add(new ModEntry(n, f, true, f.length()));
            } else if (lower.endsWith(".zip.disabled") || lower.endsWith(".dat.disabled")) {
                String clean = n.substring(0, n.length() - ".disabled".length());
                list.add(new ModEntry(clean, f, false, f.length()));
            }
        }
        list.sort(Comparator.comparing(e -> e.displayName.toLowerCase()));
        return list;
    }

    public static boolean setModEnabled(ModEntry entry, boolean enable) {
        if (entry.enabled == enable) return true;
        File parent = entry.file.getParentFile();
        File target = enable
                ? new File(parent, entry.displayName)
                : new File(parent, entry.displayName + ".disabled");
        if (target.exists()) return false;
        return entry.file.renameTo(target);
    }

    public static int countSaves(File savesDir) {
        File dir = new File(savesDir, "savegames");
        File[] files = dir.listFiles();
        if (files == null) return 0;
        int n = 0;
        for (File f : files) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(".sav")) n++;
        }
        return n;
    }
}
