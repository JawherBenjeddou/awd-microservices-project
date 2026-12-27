const { getEurekaClient } = require('../eureka/eurekaClient');
const { HttpError } = require('./httpError');

// Finds a Spring Boot service in Eureka, like lb:// does on the Spring side: the instances that
// are UP are used in turn (round robin), so a second instance of the service gets its share.
const counters = new Map();

function resolveServiceUrl(appId, fixedUrl) {
  if (fixedUrl) {
    return fixedUrl.replace(/\/$/, '');
  }
  const client = getEurekaClient();
  const instances = client
    ? client.getInstancesByAppId(appId).filter((instance) => instance.status === 'UP')
    : [];
  if (instances.length === 0) {
    throw new HttpError(503, `Aucune instance UP de ${appId} dans Eureka`, { service: appId });
  }
  const next = counters.get(appId) || 0;
  counters.set(appId, next + 1);
  const instance = instances[next % instances.length];
  const port = typeof instance.port === 'object' ? instance.port.$ : instance.port;
  return `http://${instance.ipAddr}:${port}`;
}

module.exports = { resolveServiceUrl };
