// UC1.3: Choose a new password, with the link from the email. The link ends with #token=...
import { api, leave, onSubmit } from '/shared/app.js';

onSubmit(document.querySelector('#reset-password'), async (typed) => {
  const token = new URLSearchParams(location.hash.slice(1)).get('token');
  await api('POST', '/api/auth/reset-password', { ...typed, token });
  leave('Your password is changed. Please sign in with the new one.');
});
