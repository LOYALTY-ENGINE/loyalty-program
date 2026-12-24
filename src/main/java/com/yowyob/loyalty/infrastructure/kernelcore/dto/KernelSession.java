package com.yowyob.loyalty.infrastructure.kernelcore.dto;

/**
 * Durée de vie de la session émise par KernelCore, à propager au client pour qu'il
 * rafraîchisse avant expiration au lieu de découvrir la fin de session sur un 401.
 *
 * @param emailVerified {@code null} quand KernelCore ne l'a pas renvoyé : « inconnu » et
 *                      « non vérifié » ne doivent pas être confondus, sans quoi le portail
 *                      réclamerait une vérification déjà faite.
 */
public record KernelSession(String refreshToken, Integer expiresInSeconds, Integer refreshExpiresInSeconds,
                            Boolean emailVerified) {

    public static final KernelSession UNKNOWN = new KernelSession(null, null, null, null);
}
