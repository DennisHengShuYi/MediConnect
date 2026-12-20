// What the pages of Module 2 share.
import { element, showMessage } from '/shared/app.js';

/** 250 becomes "RM 250.00". */
export const money = (amount) =>
  `RM ${Number(amount).toLocaleString('en-MY', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

/** 09:00:00 becomes "09:00". */
export const time = (text) => text.slice(0, 5);

export const timeRange = (hours) => `${time(hours.startTime)} to ${time(hours.endTime)}`;

/** A button for a row of a table. */
export function rowButton(label, action, className = 'quiet') {
  const button = element('button', { type: 'button', className }, label);
  button.addEventListener('click', action);
  return button;
}

/**
 * Returns a function that sends a change, loads the list again and shows the result above it. When the row is
 * gone or was changed by someone else, the list on the screen is old, so it is loaded again then too. Other
 * problems, such as hours that overlap, stay in the dialog, so nothing has to be typed again.
 */
export function changeList(load) {
  const main = document.querySelector('main');
  return async (send, done, isOld = (problem) => problem.code === 'NOT_FOUND') => {
    let text = done;
    let kind = 'success';
    try {
      await send();
    } catch (problem) {
      if (!isOld(problem)) throw problem;
      text = problem.message;
      kind = 'error';
    }
    try {
      await load();
    } catch {
      text = `${text} Reload the page to see the new list.`;
    }
    showMessage(main, text, kind);
  };
}
