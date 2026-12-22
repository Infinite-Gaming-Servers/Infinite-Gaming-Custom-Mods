/* SPDX-License-Identifier: GPL-3.0-only */
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
/** Non-server oracle: NightCore uses ConfigurationSection.getKeys(false) for ItemsData. */
public class BundleOrderProbe {
    static void check(String fixture,List<String> expected) throws Exception {
        var cfg=new YamlConfiguration();cfg.loadFromString(fixture);
        var section=cfg.getConfigurationSection("ItemsData");
        if(section==null || !new ArrayList<>(section.getKeys(false)).equals(expected))throw new AssertionError(expected);
    }
    public static void main(String... args)throws Exception{
        check("ItemsData: {'0': gold, '1': iron, '2': diamond}",List.of("0","1","2"));
        check("ItemsData: {'2': diamond, '0': gold, '1': iron}",List.of("2","0","1"));
        check("ItemsData:\n  '0': {Provider: vanilla}\n  '1': {Provider: vanilla}\n",List.of("0","1"));
        System.out.println("PASS official Spigot configuration preserves encounter order and does not sort or enumerate child fields.");
    }
}
