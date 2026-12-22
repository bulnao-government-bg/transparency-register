package bg.bulnao.trbg.m09.domain;

/** Първичен регистър/портал, източник на насрещна проверка (чл. 5, ал. 9 от Наредбата). */
public enum RegistrySource {
    /** Регистър БУЛСТАТ. */
    BULSTAT,
    /** Търговски регистър и регистър на ЮЛНЦ. */
    COMMERCIAL_REGISTER,
    /** ЕСГРАОН — гражданско състояние, смърт, запрещение. */
    CIVIL_REGISTRY,
    /** Единен регистър за чужденци. */
    FOREIGNER_REGISTRY
}
