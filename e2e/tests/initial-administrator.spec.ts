import { randomBytes, randomInt, randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { expect, test } from '@playwright/test';

function adminAccountUrl(): string {
  const url = process.env.E2E_ADMIN_ACCOUNT_URL;
  if (!url) throw new Error('Set E2E_ADMIN_ACCOUNT_URL for the disposable installation.');
  return url;
}

for (const { languages, expected } of [
  { languages: ['de-AT', 'en-GB'], expected: 'de' },
  { languages: ['fr-FR', 'en-GB', 'de-DE'], expected: 'en' },
  { languages: ['fr-FR'], expected: 'de' },
]) {
  test(`initial sign-in language for ${languages.join(', ')} is ${expected}`, async ({ page }) => {
    // GIVEN
    const url = adminAccountUrl();
    // STUB
    await page.addInitScript(tags => Object.defineProperty(navigator, 'languages', { value: tags }), languages);
    // WHEN
    await page.goto(url);
    // THEN
    await expect(page.getByRole('button', { name: expected === 'de' ? 'Anmelden' : 'Sign In', exact: true })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', expected);
  });
}

test('the language switch remains available when sign-in is unavailable', async ({ page }) => {
  // GIVEN
  const url = adminAccountUrl();
  // STUB
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'languages', { value: [] });
    Object.defineProperty(navigator, 'language', { value: undefined });
  });
  await page.route('**/config.json', route => route.fulfill({ status: 503, json: {} }));
  // WHEN
  await page.goto(url);
  // THEN
  await expect(page.getByRole('status')).toContainText('Die Anmeldung ist derzeit nicht möglich.');
  // WHEN
  await page.getByRole('button', { name: 'English' }).press('Enter');
  // THEN
  await expect(page.getByRole('status')).toContainText('Sign-in is unavailable.');
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
});

test('the installed administrator must change the initial password before editing their account', async ({ page }) => {
  // GIVEN
  const accountUrl = adminAccountUrl();
  const passwordFile = process.env.E2E_ADMIN_PASSWORD_FILE;
  if (!passwordFile) throw new Error('Set E2E_ADMIN_PASSWORD_FILE for the disposable installation.');
  const username = process.env.E2E_ADMIN_USERNAME ?? 'Administrator';
  const keycloakOrigin = new URL(process.env.E2E_KEYCLOAK_URL ?? 'http://away-days.test:8080').origin;
  const password = (await readFile(passwordFile, 'utf8')).replace(/\r?\n$/, '');
  const newPassword = randomBytes(64).toString('hex');
  const shortPassphrase = 'é ' + Array.from({ length: 8 }, () => String.fromCharCode(97 + randomInt(26))).join('');
  const jobTitle = `Office manager ${randomUUID()}`;

  // STUB
  // The installer, Keycloak, and User Management API are real.

  // WHEN
  await page.goto(accountUrl);
  await page.waitForURL(url => url.origin === keycloakOrigin);
  await page.getByRole('button', { name: 'Choose language' }).click();
  await page.getByRole('menuitem', { name: /Deutsch/ }).click();
  await page.getByRole('textbox', { name: 'Benutzername' }).fill(username);
  await page.locator('input[type=password]').fill(password);
  await page.getByRole('button', { name: 'Anmelden' }).click();

  // THEN
  await expect(page.locator('#password-new')).toBeVisible();
  await expect(page.getByLabel('Neues Passwort (10–128 Zeichen). Zum Beispiel vier Wörter ohne Zusammenhang, getrennt durch Leerzeichen.')).toBeVisible();
  await page.getByRole('button', { name: 'Sprache wählen' }).click();
  await page.getByRole('menuitem', { name: /English/ }).click();
  await expect(page.getByLabel('New password (10–128 characters). Try four unrelated words with spaces between them.')).toBeVisible();
  expect(new URL(page.url()).origin).toBe(keycloakOrigin);

  // WHEN
  await page.locator('#password-new').fill(newPassword);
  await page.locator('#password-confirm').fill(newPassword);
  await page.getByRole('button', { name: /^submit$/i }).click();

  // THEN
  await page.waitForURL(url => url.origin === new URL(accountUrl).origin);
  await expect(page.getByRole('textbox', { name: 'Username', exact: true })).toHaveValue(username);
  const tenant = page.getByRole('combobox', { name: 'Tenant', exact: true });
  await expect(tenant.getByRole('option', { selected: true })).toHaveText('SYSTEM');

  // WHEN
  const titleField = page.getByRole('textbox', { name: 'Job title', exact: true });
  await titleField.fill(jobTitle);
  await page.getByRole('button', { name: 'Deutsch', exact: true }).click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'de');
  await expect(page).toHaveTitle('Mein Konto · Away Days');
  await expect(page.getByRole('textbox', { name: 'Berufsbezeichnung' })).toHaveValue(jobTitle);
  await page.getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByRole('status')).toContainText('Änderungen gespeichert.');
  await page.reload();
  await expect(page.getByRole('textbox', { name: 'Berufsbezeichnung' })).toHaveValue(jobTitle);
  await page.getByRole('button', { name: 'English', exact: true }).click();
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByRole('status')).toContainText(/saved/i);
  await page.reload();

  // THEN
  await expect(titleField).toHaveValue(jobTitle);

  // WHEN
  await page.context().clearCookies();
  await page.goto(accountUrl);
  await page.getByRole('textbox', { name: /^username(?: or email)?$/i }).fill(username);
  await page.locator('input[type=password]').fill(password);
  await page.getByRole('button', { name: /^sign in$/i }).click();

  // THEN
  await expect(page.getByText('Invalid username or password.', { exact: true })).toBeVisible();

  // WHEN
  await page.locator('input[type=password]').fill(newPassword);
  await page.getByRole('button', { name: /^sign in$/i }).click();

  // THEN
  await expect(page.getByRole('textbox', { name: 'Job title', exact: true })).toHaveValue(jobTitle);

  // WHEN
  await page.getByRole('button', { name: 'Deutsch', exact: true }).click();
  await page.getByRole('button', { name: 'Passwort ändern' }).click();
  await page.waitForURL(url => url.origin === keycloakOrigin);
  await expect(page.getByLabel(/^Neues Passwort \(10–128 Zeichen\)/)).toBeVisible();
  await page.getByRole('button', { name: 'Sprache wählen' }).click();
  await page.getByRole('menuitem', { name: /English/ }).click();
  await page.locator('#password-new').fill(shortPassphrase);
  await page.locator('#password-confirm').fill(shortPassphrase);
  await page.getByRole('button', { name: /^submit$/i }).click();

  // THEN
  await expect(page.getByRole('textbox', { name: 'Username', exact: true })).toHaveValue(username);
});
