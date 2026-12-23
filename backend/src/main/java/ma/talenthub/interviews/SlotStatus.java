package ma.talenthub.interviews;

public enum SlotStatus {
    OFFERED,
    CHOSEN,
    /** Pris entre-temps : un intervenant obligatoire n'est plus libre. */
    UNAVAILABLE,
    DISCARDED
}
