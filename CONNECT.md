# Connected to the dashboard API
The address is in .env (API_BASE_URL). Deploy the updated dashboard FIRST.

Test on one phone with a clearly labelled test taxpayer and small amounts:
1. Sign in, get a pairing code, approve it on the dashboard Devices page, assigned to that officer.
2. Register a taxpayer, raise an invoice, take one payment of each type, press Sync Now.
   Cheque and bank transfer reference: "Bank name, number". These stay pending until the office verifies them.
3. Check amounts and the device cash balance on the dashboard.
4. Submit a handover in the app, confirm it on the dashboard, check the balance.
5. Lock the system on the dashboard: an online phone should sign out within about a minute.
6. Airplane mode: collection stops 24 hours after the last contact (OFFLINE_LIMIT_MILLIS).
7. Reinstall and pair again: payment history should come back.
