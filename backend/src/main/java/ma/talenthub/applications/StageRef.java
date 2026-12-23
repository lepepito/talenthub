package ma.talenthub.applications;

import java.util.UUID;

/** Une étape du pipeline d'une offre, vue par les autres modules. */
public record StageRef(UUID id, String name, StageKind kind) {
}
