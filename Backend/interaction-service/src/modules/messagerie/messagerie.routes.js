const { Router } = require('express');
const service = require('./messagerie.service');

// Mounted on /api/interactions/messagerie (see src/app.js).
const router = Router({ caseSensitive: true });

// Called by MS1 "contacter le vendeur": opens the conversation or returns the existing one.
router.post('/conversations', async (req, res) => {
  const result = await service.ouvrirConversation(req.body || {});
  res.status(result.nouvelle ? 201 : 200).json(result);
});

// Called by MS1 (inspection, accepted offer): AutoWorld message in the buyer/seller conversation.
router.post('/conversations/systeme', async (req, res) => {
  res.status(201).json(await service.messageSysteme(req.body || {}));
});

// Inbox of a user, each conversation with the live status of its listing (MS6 -> MS1).
router.get('/conversations', async (req, res) => {
  res.json(await service.boiteDeReception(req.get('X-Profile-Id'), req.get('Authorization')));
});

router.get('/conversations/:id/messages', async (req, res) => {
  res.json(await service.messages(req.params.id, req.get('X-Profile-Id')));
});

// A participant writes; refused and conversation closed if MS1 says the car is gone (MS6 -> MS1).
router.post('/conversations/:id/messages', async (req, res) => {
  res.status(201).json(await service.envoyerMessage(req.params.id, { ...req.body, auteurId: req.get('X-Profile-Id') }, req.get('Authorization')));
});

module.exports = router;
