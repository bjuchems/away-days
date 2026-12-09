import type { HttpInterceptorFn } from '@angular/common/http';
import { context, propagation, trace } from '@opentelemetry/api';
import { WebTracerProvider } from '@opentelemetry/sdk-trace-web';
import Keycloak from 'keycloak-js';
import { defer, finalize, switchMap } from 'rxjs';
import type { LanguageService } from './language';

let session: Keycloak;

export async function initializeSession(languageService: LanguageService): Promise<void> {
  const response = await fetch('/config.json');
  const config: unknown = await response.json();
  if (!response.ok || !config || typeof config !== 'object' || !('url' in config) || typeof config.url !== 'string') {
    throw new Error('Invalid identity configuration');
  }
  new WebTracerProvider().register();
  session = new Keycloak({ url: config.url, realm: 'away-days', clientId: 'admin-ui' });
  let completedPasswordChange = false;
  session.onActionUpdate = (status, action) => {
    completedPasswordChange = status === 'success' && action === 'UPDATE_PASSWORD';
  };
  await session.init({ onLoad: 'login-required', pkceMethod: 'S256', checkLoginIframe: false, locale: languageService.current() });
  languageService.useLoginLanguage(session.idTokenParsed?.locale, completedPasswordChange);
}

export function signOut(): Promise<void> {
  return session.logout({ redirectUri: window.location.origin });
}

export async function changePassword(language: string): Promise<void> {
  const url = new URL(await session.createLoginUrl({
    action: 'UPDATE_PASSWORD', redirectUri: window.location.origin + '/account', locale: language,
  }));
  url.hash = new URLSearchParams({ 'password-language': language }).toString();
  window.location.assign(url.href);
}

export const apiAccess: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/')) return next(req);
  return defer(() => session.updateToken(30)).pipe(switchMap(() => {
    const span = trace.getTracer('admin-ui').startSpan(req.method + ' ' + req.url);
    const headers: Record<string, string> = { Authorization: 'Bearer ' + session.token };
    propagation.inject(trace.setSpan(context.active(), span), headers);
    return next(req.clone({ setHeaders: headers })).pipe(finalize(() => span.end()));
  }));
};
