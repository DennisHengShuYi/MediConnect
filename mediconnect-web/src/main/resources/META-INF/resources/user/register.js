// UC1.1: Register as a patient or a doctor.
import { api, onSubmit, today } from '/shared/app.js';

const form = document.querySelector('#register');
const sections = { PATIENT: document.querySelector('#patient'), DOCTOR: document.querySelector('#doctor') };

/** Shows the questions for this role. What is in a disabled section is not sent. */
function showQuestions() {
  for (const [role, section] of Object.entries(sections)) {
    section.hidden = form.role.value !== role;
    section.disabled = section.hidden;
  }
}

document.querySelector('#date-of-birth').max = today();
form.addEventListener('change', showQuestions);
showQuestions();

onSubmit(form, async (typed) => {
  const account = await api('POST', '/api/auth/register', {
    ...typed,
    // The server reads an empty choice as an unknown one, so send "nothing chosen" instead.
    dateOfBirth: typed.dateOfBirth || null,
    gender: typed.gender || null,
  });
  document.querySelector('#next-step').textContent =
    account.status === 'PENDING'
      ? 'An admin will check your details. You can sign in after they approve your account.'
      : 'You can sign in now.';
  form.hidden = true;
  document.querySelector('#done').hidden = false;
});
