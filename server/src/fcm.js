import crypto from 'node:crypto';

/** FCM HTTP v1 istemcisi; ek paket gerektirmez. */
export class Fcm {
  constructor(account, fetchImpl = fetch, now = Date.now) {
    this.account = account;
    this.fetch = fetchImpl;
    this.now = now;
    this.token = null;
  }

  async #accessToken() {
    if (this.token && this.token.until > this.now()) return this.token.value;
    const iat = Math.floor(this.now() / 1000);
    const enc = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
    const unsigned = `${enc({ alg: 'RS256', typ: 'JWT' })}.${enc({
      iss: this.account.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: 'https://oauth2.googleapis.com/token',
      iat, exp: iat + 3600,
    })}`;
    const signature = crypto.createSign('RSA-SHA256').update(unsigned).sign(this.account.private_key, 'base64url');
    const res = await this.fetch('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'content-type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        assertion: `${unsigned}.${signature}`,
      }),
      signal: AbortSignal.timeout(10000),
    });
    const body = await res.json();
    if (!res.ok) throw new Error(`Firebase kimlik doğrulaması başarısız (${res.status})`);
    this.token = { value: body.access_token, until: this.now() + (body.expires_in - 120) * 1000 };
    return this.token.value;
  }

  /** Bir cihaz birden çok konuya abone olsa da koşul sayesinde tek bildirim alır. */
  async send({ topics, data, ttl = 900 }) {
    const res = await this.fetch(
      `https://fcm.googleapis.com/v1/projects/${this.account.project_id}/messages:send`,
      {
        method: 'POST',
        headers: { authorization: `Bearer ${await this.#accessToken()}`, 'content-type': 'application/json' },
        body: JSON.stringify({
          message: {
            condition: topics.map((t) => `'${t}' in topics`).join(' || '),
            data,
            android: { priority: 'HIGH', ttl: `${ttl}s` },
          },
        }),
        signal: AbortSignal.timeout(10000),
      },
    );
    if (!res.ok) throw new Error(`FCM ${res.status}`);
  }
}
