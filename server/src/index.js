import { loadConfig, SPORTS, isConfigured } from './config.js';
import { createApp, createServices } from './app.js';
import { Fcm } from './fcm.js';
import { Notifier } from './notifier.js';

const config = loadConfig();
const services = createServices(config);
const server = createApp(config, { services });

server.listen(config.port, () => {
  console.log(`Santra sunucusu ${config.port} portunda çalışıyor.`);
  console.log(`Veri gelen sporlar: ${SPORTS.filter((s) => isConfigured(config, s)).join(', ') || 'yok (API anahtarı tanımlı değil)'}`);
});

let notifier = null;
if (config.firebaseServiceAccount) {
  notifier = new Notifier(config, services, new Fcm(config.firebaseServiceAccount));
  notifier.start();
  console.log('Bildirimler açık.');
} else {
  console.log('FIREBASE_SERVICE_ACCOUNT tanımlı değil; bildirimler kapalı.');
}

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => {
    notifier?.stop();
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(0), 3000).unref();
  });
}
