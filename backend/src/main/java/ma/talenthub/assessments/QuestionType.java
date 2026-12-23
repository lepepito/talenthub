package ma.talenthub.assessments;

/** Les choix se corrigent seuls ; le code et les réponses libres, à la main. */
public enum QuestionType {
    SINGLE_CHOICE,
    MULTIPLE_CHOICE,
    CODE,
    OPEN;

    public boolean automatic() {
        return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE;
    }
}
