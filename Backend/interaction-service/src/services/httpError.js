// Error carrying an HTTP status. Thrown by services, turned into a JSON answer by the error
// handler in app.js, with the same shape as the Spring Boot services:
// { "status": 409, "error": "Conflict", "message": "..." }
class HttpError extends Error {
  constructor(status, message, details = {}) {
    super(message);
    this.status = status;
    this.details = details;
  }
}

module.exports = { HttpError };
