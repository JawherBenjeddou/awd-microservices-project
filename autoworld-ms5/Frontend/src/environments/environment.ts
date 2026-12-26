export const environment = {
  /** All calls go through the Spring Cloud Gateway */
  apiUrl: 'http://localhost:8080',
  keycloak: {
    url: 'http://localhost:8180',
    realm: 'autoworld',
    clientId: 'autoworld-frontend',
  },
};
