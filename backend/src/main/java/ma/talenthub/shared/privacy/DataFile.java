package ma.talenthub.shared.privacy;

/** Un fichier à joindre à l'export des données d'une personne. */
public record DataFile(String name, byte[] content) {
}
