package ma.talenthub.charge;

/** Réglages communs, tous modifiables par variable d'environnement. */
final class Config {

    static final String API = env("API_URL", "http://localhost:8080");
    static final String SEARCH = env("SEARCH_URL", "http://localhost:9200");
    static final String DB = env("DB_URL", "jdbc:postgresql://localhost:5432/talenthub");
    /** Le propriétaire du schéma : le générateur de volume écrit directement en base. */
    static final String DB_USER = env("DB_OWNER", "talenthub");
    static final String DB_PASSWORD = env("DB_OWNER_PASSWORD", "talenthub");
    static final String PASSWORD = env("CHARGE_PASSWORD", "charge-talenthub-2026");

    private Config() {
    }

    static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
