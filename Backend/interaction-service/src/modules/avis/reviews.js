const { Router } = require('express');
const { DataTypes, fn, col, UniqueConstraintError } = require('sequelize');
const { sequelize } = require('../../config/db');
const { publish } = require('../../config/rabbitmq');

const Review = sequelize.define('Review', {
  appointmentId: { type: DataTypes.UUID, primaryKey: true },
  garageId: { type: DataTypes.UUID, allowNull: false },
  author: { type: DataTypes.UUID, allowNull: false },
  rating: { type: DataTypes.INTEGER, allowNull: false },
  comment: { type: DataTypes.STRING(500), allowNull: false },
}, { indexes: [{ fields: ['garageId'] }] });

const router = Router({ caseSensitive: true });
const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

router.get('/garages/:id/summary', async (req, res) => {
  const garageId = req.params.id;
  if (!uuid.test(garageId)) return res.sendStatus(400);
  const summary = await Review.findOne({
    where: { garageId },
    attributes: [[fn('COUNT', col('rating')), 'count'], [fn('AVG', col('rating')), 'average']],
    raw: true,
  });
  res.json({ garageId, count: Number(summary.count),
    averageRating: summary.average == null ? null : Number(Number(summary.average).toFixed(2)) });
});

router.get('/garages/:id', async (req, res) => {
  if (!uuid.test(req.params.id)) return res.sendStatus(400);
  res.json(await Review.findAll({ where: { garageId: req.params.id },
    attributes: ['rating', 'comment', 'createdAt'], order: [['createdAt', 'DESC']], limit: 50 }));
});

router.post('/', async (req, res) => {
  const { appointmentId, rating, comment = '' } = req.body || {};
  if (!uuid.test(appointmentId) || !Number.isInteger(rating) || rating < 1 || rating > 5 ||
      typeof comment !== 'string' || comment.length > 500) return res.sendStatus(400);
  // MS3 validates the JWT, the appointment owner and the final status.
  let response;
  try {
    const url = process.env.REPAIR_URL || 'http://localhost:8083';
    response = await fetch(url + '/api/internal/review/' + appointmentId, {
      headers: { Authorization: req.get('Authorization') || '' }, signal: AbortSignal.timeout(4000),
    });
  } catch {
    return res.sendStatus(503);
  }
  if (!response.ok) return res.sendStatus(response.status);
  const { customerId: author, garageId } = await response.json();
  try {
    await Review.create({ appointmentId, author, garageId, rating, comment: comment.trim() });
    // MS5 keeps the average rating of each professional: it consumes this event.
    await publish('autoworld.events', 'review.posted',
      { reviewId: appointmentId, garageId, note: rating, occurredAt: new Date().toISOString() });
    res.status(201).json({ appointmentId, garageId, rating });
  } catch (error) {
    if (error instanceof UniqueConstraintError) return res.status(409).json({ message: 'Avis déjà enregistré' });
    throw error;
  }
});

module.exports = router;
