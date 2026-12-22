// SPDX-License-Identifier: GPL-3.0-only
import java.lang.reflect.InvocationTargetException;
import java.util.Properties;

/** Verifies gateway startup rejects bad keys before credentials, ledger access or bind. */
public final class GatewayRewardConfigCheck {
    public static void main(String[] args) throws Exception {
        if(args.length!=0) throw new IllegalArgumentException();
        var ctor=Class.forName("dev.igs.recovery.gateway.GatewayMain").getDeclaredConstructor(Properties.class);
        ctor.setAccessible(true);
        for (String value : new String[]{"Promo.V1","normal","a".repeat(33),"v-1_key"}) {
            var properties=new Properties();
            properties.setProperty("bind.host","localhost");
            properties.setProperty("bind.port","1");
            properties.setProperty("reward.key",value);
            properties.setProperty("reward.amount","0"); // Always stop before service setup.
            boolean valid=value.equals("normal")||value.equals("v-1_key");
            String expected=valid?"Invalid numeric configuration":"Invalid ExcellentCrates key ID";
            try { ctor.newInstance(properties); throw new AssertionError("Reached service setup"); }
            catch(InvocationTargetException ex) {
                if (!(ex.getCause() instanceof IllegalArgumentException cause) || !expected.equals(cause.getMessage()))
                    throw new AssertionError("Unexpected startup decision",ex.getCause());
            }
        }
        System.out.println("PASS actual gateway rejects unsupported keys, and reaches quantity validation for supported ones");
    }
}
