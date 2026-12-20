package com.infinitecommunications.chat.client;

import java.util.function.Function;
import java.util.function.Predicate;

import net.minecraft.client.gui.screens.Screen;

/** Built-in room view with an optional replacement screen. */
public final class RoomsUi {

    private static Function<String, Screen> opener = RoomsScreen::new;
    private static Predicate<Screen> isRooms = screen -> screen instanceof RoomsScreen;
    private static Function<Screen, String> typing = screen -> ((RoomsScreen) screen).typingText();

    private RoomsUi() {
    }

    /** Appele une fois par l'addon, a son chargement. */
    public static void register(Function<String, Screen> open, Predicate<Screen> recognise, Function<Screen, String> typingText) {
        opener = open;
        isRooms = recognise;
        typing = typingText;
    }

    public static boolean installed() {
        return opener != null;
    }

    /** L'ecran des salons, avec ce texte deja tape ; null sans l'addon. */
    public static Screen create(String text) {
        return opener == null ? null : opener.apply(text);
    }

    public static boolean isRooms(Screen screen) {
        return screen != null && isRooms.test(screen);
    }

    /** Ce que le joueur ecrit dans l'ecran des salons, pour "est en train d'ecrire". */
    public static String typingText(Screen screen) {
        return isRooms(screen) ? typing.apply(screen) : "";
    }
}
