// UC1.2: Sign in.
import { api, enter, isSignedIn, onSubmit, showMessage, takeNotice } from '/shared/app.js';

const form = document.querySelector('#sign-in');

if (isSignedIn()) location.replace('/home.html');
showMessage(form, takeNotice());

onSubmit(form, async (typed) => {
  const { token } = await api('POST', '/api/auth/sign-in', typed);
  enter(token);
});
