const { onRequest } = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");

exports.healthCheck = onRequest((req, res) => {
  logger.info("CareSync Functions emulator health check invoked");
  res.status(200).json({ status: "ok", service: "caresync-functions" });
});
