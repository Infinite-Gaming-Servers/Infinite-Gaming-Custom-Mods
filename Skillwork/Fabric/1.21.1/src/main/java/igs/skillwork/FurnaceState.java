// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.UUID;
import net.minecraft.class_1799;

public interface FurnaceState {
    record Fuel(UUID owner,Object connection,class_1799 item){}
    record Pending(UUID owner,Object connection,class_1799 raw){}
    Fuel skillwork$fuel();
    void skillwork$fuel(Fuel f);
    Pending skillwork$pending();
    void skillwork$pending(Pending p);
    Smelting.Ticket skillwork$ticket();
    void skillwork$ticket(Smelting.Ticket t);
    class_1799 skillwork$physical();
    void skillwork$physical(class_1799 item);
    boolean skillwork$cleanRecipe();
    boolean skillwork$oneRecipe();
}
