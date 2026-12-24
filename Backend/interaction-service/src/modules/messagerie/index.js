// Messagerie module (owner: Jawher Benjeddou). Loading it registers its Sequelize models.
require('./models');
const router = require('./messagerie.routes');
const { setupMessagerieConsumers } = require('./messagerie.consumers');

module.exports = { router, setupMessagerieConsumers };
