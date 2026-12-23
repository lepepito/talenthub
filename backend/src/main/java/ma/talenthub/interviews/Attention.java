package ma.talenthub.interviews;

/** Ce qui demande une action du recruteur sur un entretien. */
public enum Attention {
    /** Un intervenant a déplacé l'événement dans son agenda. */
    EVENT_MOVED,
    /** Un intervenant a supprimé ou annulé l'événement dans son agenda. */
    EVENT_DELETED,
    /** Un nouvel événement occupe un intervenant obligatoire pendant l'entretien. */
    CONFLICT,
    /** Un agenda n'a pas pu être lu : sa disponibilité n'est plus vérifiée. */
    CALENDAR_UNAVAILABLE,
    /** Aucun des créneaux proposés ne convient au candidat. */
    SLOTS_DECLINED,
    /** Le candidat ne pourra pas venir à l'horaire confirmé. */
    CANDIDATE_UNAVAILABLE,
    /** Tous les créneaux proposés ont été pris entre-temps. */
    NO_SLOT_LEFT
}
