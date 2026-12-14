import { element, menuFor, openPage } from '/shared/app.js';

const me = await openPage();

document.querySelector('#welcome').textContent = `Welcome, ${me.name}`;
document.querySelector('#tiles').append(
  ...menuFor(me.role)
    .filter((item) => item.about)
    .map((item) =>
      element(
        'a',
        { className: 'tile', href: item.address },
        element('strong', {}, item.label),
        element('span', { className: 'muted' }, item.about),
      ),
    ),
);
