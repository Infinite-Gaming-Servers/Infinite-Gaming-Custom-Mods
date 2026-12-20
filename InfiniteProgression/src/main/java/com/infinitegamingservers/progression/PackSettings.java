package com.infinitegamingservers.progression;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

record PackSettings(UUID id, String url, String sha1, Boolean required, String prompt) {
    PackSettings {
        if (url == null || sha1 == null || required == null || prompt == null || prompt.length() > 256) {
            throw new IllegalArgumentException("Invalid resource pack settings");
        }
        if (!url.isEmpty()) {
            var uri = URI.create(url);
            if (id == null || !sha1.matches("[a-fA-F0-9]{40}") || uri.getHost() == null
                    || !Set.of("https", "http").contains(uri.getScheme()) || uri.getUserInfo() != null) {
                throw new IllegalArgumentException("Pack distribution requires HTTP(S), an ID and SHA-1");
            }
        }
    }

    boolean matchesVanilla(UUID vanillaId, String hash) {
        return sha1.isEmpty() ? vanillaId != null && vanillaId.equals(id) : sha1.equalsIgnoreCase(hash);
    }
}
