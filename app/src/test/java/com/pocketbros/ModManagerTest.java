package com.pocketbros;

import com.pocketbros.runtime.ModManager;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ModManagerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void distinguishesStockDatsAndTogglesUserMods() throws Exception {
        File gameDir = tmp.newFolder("game");
        File win32 = new File(gameDir, "win32");
        File data = new File(gameDir, "data");
        win32.mkdirs();
        data.mkdirs();

        assertFalse(ModManager.isGameInstalled(gameDir));
        new File(win32, "BattleBrothers.exe").createNewFile();
        new File(data, "data_001.dat").createNewFile();
        new File(data, "data_008.dat").createNewFile();
        new File(data, ModManager.MOBILE_UI_MOD_NAME).createNewFile();
        File modZip = new File(data, "mod_hooks.zip");
        modZip.createNewFile();

        assertTrue(ModManager.isGameInstalled(gameDir));
        assertEquals(2, ModManager.countStockDats(gameDir));

        List<ModManager.ModEntry> mods = ModManager.listUserMods(gameDir);
        assertEquals(1, mods.size());
        assertEquals("mod_hooks.zip", mods.get(0).displayName);
        assertTrue(mods.get(0).enabled);

        assertTrue(ModManager.setModEnabled(mods.get(0), false));
        List<ModManager.ModEntry> disabled = ModManager.listUserMods(gameDir);
        assertEquals(1, disabled.size());
        assertFalse(disabled.get(0).enabled);

        assertTrue(ModManager.setModEnabled(disabled.get(0), true));
        assertTrue(ModManager.listUserMods(gameDir).get(0).enabled);
    }
}
