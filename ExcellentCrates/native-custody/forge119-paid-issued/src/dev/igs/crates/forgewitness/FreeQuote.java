package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Only detached first-generation free-opening proof; exact existing fixture identity and raw receipt binding. */
record FreeQuote(UUID owner, UUID attempt, UUID lease, int slot, String base) {
    static final String REALM="isolated-slot-realm", EPOCH="isolated-slot-epoch-01", CRATE="gold", KEY="normal", ITEM="minecraft:gold_ingot";
    static final int COUNT=2;
    FreeQuote{
        if(owner==null||attempt==null||lease==null||owner.equals(attempt)||owner.equals(lease)||attempt.equals(lease)
            ||slot<1||slot>35||base==null||!base.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Unsupported first-generation free receipt");
    }
    static byte[] id(UUID u){
        return ByteBuffer.allocate(16).putLong(u.getMostSignificantBits()).putLong(u.getLeastSignificantBits()).array();
    }
    static String sha(byte[] b){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    String binding(){
        var raw=new ByteArrayOutputStream();
        // Byte-for-byte existing protected owner Quote.binding() schema, for first generation only.
        try(var d=new DataOutputStream(raw)){
            d.writeUTF("igs.lab.free.slot-reservation.v1"); d.write(id(owner));d.write(id(attempt));d.writeUTF(REALM);d.writeUTF(EPOCH);
            d.writeLong(1);d.writeBoolean(false);d.writeInt(slot);d.writeUTF(CRATE);d.writeUTF(KEY);
            d.writeUTF(ITEM);d.writeInt(COUNT);d.writeUTF(base);d.write(id(lease));
        }catch(IOException e){throw new UncheckedIOException(e);}
        return sha(raw.toByteArray());
    }
}
