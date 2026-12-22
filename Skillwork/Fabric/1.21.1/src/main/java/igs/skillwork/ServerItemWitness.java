// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import net.minecraft.*;
import igs.skillwork.mixin.*;

/** An accepted vanilla spawn must be the exact live entity indexed in the same world and section. */
final class ServerItemWitness {
    static boolean registered(class_3218 w,class_1542 item){
        return item.getClass()==class_1542.class&&indexed(w,item);
    }
    static boolean bobber(class_3218 w,class_1536 e){
        return e.getClass()==class_1536.class&&indexed(w,e);
    }
    static boolean tameable(class_3218 w,class_1321 e){
        return (e.getClass()==class_1451.class||e.getClass()==class_1453.class)&&indexed(w,e);
    }
    private static boolean indexed(class_3218 w,class_1297 item){
        if(!w.method_8503().method_18854()||item.method_31481()||item.method_37908()!=w)return false;
        var visible=w.method_14190(item.method_5667());
        if(visible!=null)return visible==item;
        var manager=((DropManagerAccess)w).skillwork$entities();
        if(!manager.method_31827(item.method_5667()))return false;
        var exact=((DropSectionsAccess)manager).skillwork$sections().method_31785(class_4076.method_33706(item.method_24515()));
        return exact!=null&&exact.method_31766().limit(512).anyMatch(e->e==item);
    }
    private ServerItemWitness(){}
}
