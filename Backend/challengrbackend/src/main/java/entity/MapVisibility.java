package entity;

/** Wer den Spieler auf der Karte sehen darf (immer nur in der Nähe und nur ungefähr). */
public enum MapVisibility {
    EVERYONE, FRIENDS, NOBODY;

    /** null, wenn der Text keine der drei Stufen ist. */
    public static MapVisibility parse(String text) {
        for (MapVisibility v : values()) if (v.name().equals(text)) return v;
        return null;
    }
}
