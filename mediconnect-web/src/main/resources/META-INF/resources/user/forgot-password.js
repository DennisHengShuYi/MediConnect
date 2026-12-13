// UC1.3: Ask for a link to choose a new password.
import { api, onSubmit, showMessage } from '/shared/app.js';

const form = document.querySelector('#forgot-password');

onSubmit(form, async (typed) => {
  const answer = await api('POST', '/api/auth/forgot-password', typed);
  showMessage(form, answer.message);
});
