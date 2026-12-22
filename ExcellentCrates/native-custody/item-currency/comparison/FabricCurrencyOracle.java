package dev.igs.crates.preview;
import java.nio.file.*;
import net.minecraft.*;
/** Independent reference: public Fabric 6385de3 API plus its own real detached native registry. */
public final class FabricCurrencyOracle{
 public static void main(String[] args)throws Exception{
    class_155.method_36208();class_2966.method_12851();
    var reg=class_5455.method_40302(class_7923.field_41167);
    Path dir=Path.of(args[0]);Files.createDirectory(dir);Files.createDirectory(dir.resolve("crates"));
    Files.writeString(dir.resolve("config.yml"),"Rewards:\n  Rarities: {beta: {Name: Optional, Weight: 5}, alpha: {Name: Even, Weight: 5}}\n");
    Files.writeString(dir.resolve("currencies.yml"),"Items: {igs_metal: {Tag: {DataVersion: 4556, Value: '{count:1,id:\"minecraft:iron_ingot\"}'}}}\n");
    Files.writeString(dir.resolve("crates/garden.yml"),"Name: Independent\nPreview: {Enabled: true, Id: default}\nOpeningLimits: {Amount: 9}\nOpeningCooldown: {Enabled: true, Value: 45}\nCostOptions: {price: {Enabled: true, Name: Price, Entries: {row: {Type: currency, Currency: igs_metal, Amount: 3}}}}\nRewards:\n  List:\n    gem: {Type: ITEM, Weight: 3, Rarity: alpha, ItemsData: {'0': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{count:4,id:\"minecraft:diamond\"}'}}}}\n");
    var b=ConfiguredOffer.readItemCurrency(dir,"garden",reg).orElseThrow();var price=b.itemPrice().orElseThrow();var o=b.describe("gem").orElseThrow();
    if(!price.currency().equals("igs_metal")||!price.material().equals("minecraft:iron_ingot")||price.amount()!=3||o.quantity()!=4)throw new AssertionError();
    System.out.println("FABRIC_REFERENCE "+b.digest()+" / 3 iron / 4 diamonds");
 }
}
