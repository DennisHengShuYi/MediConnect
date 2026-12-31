import {
  api, element, onSubmit, openPage, setUpDialog, showMessage, showTable, words,
} from '/shared/app.js';

const me = await openPage('PATIENT', 'DOCTOR');
const isPatient = me.role === 'PATIENT';
const main = document.querySelector('main');
const history = document.querySelector('#history');
const addNotes = document.querySelector('#add-notes');
const patientSelect = document.querySelector('#patient');
const appointmentSelect = document.querySelector('#appointment');
const pdf = document.querySelector('#download-pdf');
const reportError = (error) => showMessage(main, error.message, 'error');

let successTimer;

function showSuccess(text) {
  window.clearTimeout(successTimer);
  showMessage(main, text);
  const message = main.querySelector(':scope > .message');
  successTimer = window.setTimeout(() => {
    message?.remove();
  }, 3000);
}

const dateTime = (value) => value?.replace('T', ' ').slice(0, 16) ?? '';

let appointments = [];
let selectedPatient;

function button(label, action) {
  const control = element('button', { type: 'button', className: 'quiet' }, label);
  control.addEventListener('click', async () => {
    control.disabled = true;
    showMessage(main, null);
    try {
      await action();
    } catch (error) {
      reportError(error);
    } finally {
      control.disabled = false;
    }
  });
  return control;
}

const openNotes = setUpDialog(document.querySelector('#notes-dialog'), async (values, record) => {
  await api('PUT', '/api/records/' + record.id + '/notes', { notes: values.notes });
  showSuccess('Consultation notes updated.');
  await refreshHistory().catch((error) => {
    reportError(new Error('Notes were saved. Reopen the patient’s history to refresh it. ' + error.message));
  });
});

const openDiagnosis = setUpDialog(document.querySelector('#diagnosis-dialog'), async (values, record) => {
  await api('PUT', '/api/records/' + record.id + '/diagnosis', { diagnosis: values.diagnosis });
  await refreshHistory();
  showSuccess('Diagnosis saved.');
});

function showHistory(data) {
  document.querySelector('#history-title').textContent = isPatient
    ? 'My medical history'
    : 'Medical history for ' + data.patientName;

  const allergyColumns = [
    { label: 'Allergy', show: (row) => row.name },
    { label: 'Severity', show: (row) => words(row.severity) },
  ];
  if (isPatient) {
    allergyColumns.push({
      label: 'Action',
      show: (row) => button('Remove', async () => {
        if (!window.confirm('Remove ' + row.name + '?')) return;
        await api('DELETE', '/api/allergies/' + row.id);
        await refreshHistory();
        showSuccess('Allergy removed.');
      }),
    });
  }
  showTable(document.querySelector('#allergies'), data.allergies, allergyColumns, 'No allergies recorded.');

  const consultationColumns = [
    { label: 'Date and time', show: (row) => dateTime(row.consultedAt) },
    { label: 'Doctor', show: (row) => row.doctorName },
    { label: 'Notes', show: (row) => row.notes },
    { label: 'Diagnosis', show: (row) => row.diagnosis ?? 'Awaiting diagnosis' },
  ];
  if (!isPatient) {
    consultationColumns.push({
      label: 'Action',
      show: (row) => {
        if (row.doctorId !== (me.id ?? me.userId)) return '';
        return element('div', { className: 'record-actions' },
          button('Edit notes', () => {
            openNotes(row);
            document.querySelector('#edit-notes').value = row.notes;
          }),
          button(row.diagnosis ? 'Change diagnosis' : 'Add diagnosis', () => {
            openDiagnosis(row);
            document.querySelector('#diagnosis').value = row.diagnosis ?? '';
          }),
        );
      },
    });
  }
  showTable(document.querySelector('#consultations'), data.records, consultationColumns, 'No records found.');
  history.hidden = false;

  if (isPatient) {
    pdf.disabled = data.records.length === 0;
    return;
  }

  const recorded = new Set(data.records.map((row) => row.appointmentId));
  const eligible = appointments.filter((row) =>
    row.patientId === selectedPatient && row.status === 'COMPLETED' && !recorded.has(row.id));
  appointmentSelect.replaceChildren(element('option', { value: '' }, 'Select appointment'));
  for (const row of eligible) {
    appointmentSelect.append(element('option', { value: row.id }, dateTime(row.startTime)));
  }
  addNotes.hidden = eligible.length === 0;
}

async function refreshHistory() {
  const route = isPatient ? '/api/records/me' : '/api/records/patient/' + selectedPatient;
  showHistory(await api('GET', route));
}

if (isPatient) {
  document.querySelector('#patient-actions').hidden = false;
  const form = document.querySelector('#add-allergy');
  onSubmit(form, async (values) => {
    await api('POST', '/api/allergies', values);
    form.reset();
    await refreshHistory();
    showSuccess('Allergy added.');
  });

  pdf.addEventListener('click', async () => {
    pdf.disabled = true;
    showMessage(main, null);
    try {
      const file = await api('GET', '/api/records/me/pdf', undefined, { download: true });
      const url = URL.createObjectURL(file);
      const link = element('a', { href: url, download: 'medical-history.pdf' });
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      showMessage(main, error.message + ' Please try downloading the PDF again.', 'error');
    } finally {
      pdf.disabled = false;
    }
  });

  await refreshHistory().catch(reportError);
} else {
  document.querySelector('#doctor-actions').hidden = false;
  onSubmit(document.querySelector('#view-patient'), async (values) => {
    history.hidden = true;
    addNotes.hidden = true;
    selectedPatient = Number(values.patientId);
    addNotes.reset();
    await refreshHistory();
  });

  onSubmit(addNotes, async (values) => {
      const diagnosis = values.diagnosis.trim();
      const record = await api('POST', '/api/records', {
        appointmentId: Number(values.appointmentId),
        notes: values.notes,
      });

      addNotes.reset();
      addNotes.hidden = true;

      let diagnosisError;
      if (diagnosis) {
        try {
          await api('PUT', '/api/records/' + record.id + '/diagnosis', { diagnosis });
        } catch (error) {
          diagnosisError = error;
        }
      }

      try {
        await refreshHistory();
      } catch (error) {
        const message = diagnosisError
          ? 'Notes were saved. Reopen the patient’s history to retry the diagnosis.'
          : 'The consultation was saved. Reopen the patient’s history to refresh it.';
        reportError(new Error(message + ' ' + error.message));
        return;
      }

      if (diagnosisError) {
        reportError(new Error(
          'Notes were saved. Use Add diagnosis or Change diagnosis to retry. ' + diagnosisError.message
        ));
        return;
      }

      showSuccess(diagnosis
        ? 'Consultation notes and diagnosis saved.'
        : 'Consultation notes saved.');
    });

  try {
    appointments = await api('GET', '/api/appointments');
    const patients = new Map(appointments.map((row) => [row.patientId, row.patientName]));
    for (const [id, name] of patients) {
      patientSelect.append(element('option', { value: id }, name + ' (#' + id + ')'));
    }
    patientSelect.disabled = patients.size === 0;
    document.querySelector('#view-history').disabled = patients.size === 0;
    if (!patients.size) showMessage(main, 'No patients with appointments yet.');
  } catch (error) {
    reportError(error);
  }
}