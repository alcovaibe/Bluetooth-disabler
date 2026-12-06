import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import { test } from 'node:test';

const root = new URL('../', import.meta.url);
const read = path => readFileSync(new URL(path, root), 'utf8');
const contract = JSON.parse(read('config/site-urls.json'));

test('GitHub Pages home and 404 fallback normalize old policy addresses directly', () => {
  for (const file of ['index.html', '404.html']) {
    const scripts = [...read(`docs/github-pages-redirect/${file}`).matchAll(/<script>([\s\S]*?)<\/script>/g)];
    assert.equal(scripts.length, 1);
    for (const [old, target] of [['/index.html', '/'], ...Object.values(contract.privacy).map(path => [path + '.html', path])]) {
      let destination;
      vm.runInNewContext(scripts[0][1], {
        window: { location: {
          pathname: '/Bluetooth-disabler' + old, search: '?source=old', hash: '#section',
          replace(value) { destination = value; },
        } },
      });
      assert.equal(destination, contract.origin + target + '?source=old#section');
    }
  }
});
