declare module 'react-router' {
  interface AppLoadContext {
    /** Valeur à usage unique de la politique de sécurité du contenu. */
    nonce?: string;
    /** Adresse du visiteur, transmise à l'API pour la limitation de débit. */
    clientIp?: string;
  }
}

export {};
