package ma.talenthub.parsing;

import tools.jackson.databind.json.JsonMapper;

/** Le vrai référentiel, chargé sans démarrer l'application. */
public final class ReferentialFixture {

    private ReferentialFixture() {
    }

    public static Referential load() {
        return new Referential(JsonMapper.builder().build());
    }
}
