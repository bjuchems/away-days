import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { LanguageService, type AccountStatus } from './language';
import { changePassword, initializeSession, signOut } from './session';

interface Tenant { readonly id: string; readonly name: string; }
interface Account {
  readonly id: string; readonly username: string; readonly firstName: string | null;
  readonly lastName: string | null; readonly email: string | null; readonly jobTitle: string | null;
  readonly notes: string | null; readonly tenantId: string; readonly roles: readonly string[];
}

@Component({
  selector: 'ad-account', imports: [ReactiveFormsModule], templateUrl: './profile.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccountPage {
  private readonly http = inject(HttpClient);
  private readonly builder = inject(NonNullableFormBuilder);
  protected readonly language = inject(LanguageService);
  protected readonly text = this.language.text;
  protected readonly form = this.builder.group({
    username: ['', Validators.required], firstName: '', lastName: '', email: ['', Validators.email],
    jobTitle: '', notes: '', tenantId: ['', Validators.required], administrator: false,
  });
  protected readonly account = signal<Account | null>(null);
  protected readonly tenants = signal<readonly Tenant[]>([]);
  protected readonly status = signal<AccountStatus | null>('opening');
  protected readonly signedIn = signal(false);
  protected readonly busy = signal(false);
  protected readonly signOut = signOut;

  constructor() { void this.load(); }

  protected changePassword(): Promise<void> {
    return changePassword(this.language.current());
  }

  protected async save(): Promise<void> {
    if (this.busy() || this.form.invalid) return;
    const account = this.account();
    if (!account) return;
    const { administrator, ...fields } = this.form.getRawValue();
    this.busy.set(true);
    this.status.set('saving');
    try {
      const updated = await firstValueFrom(this.http.put<Account>('/api/accounts/' + account.id, {
        ...fields, email: fields.email || null, roles: administrator ? ['SYSTEM_ADMINISTRATOR'] : [],
      }));
      if (!updated.roles.includes('SYSTEM_ADMINISTRATOR')) {
        this.account.set(null);
        this.status.set('savedWithoutAccess');
      } else {
        this.account.set(updated);
        this.status.set('saved');
      }
    } catch (error) {
      this.showError(error, 'saveFailed');
    } finally { this.busy.set(false); }
  }

  private async load(): Promise<void> {
    try {
      await initializeSession(this.language);
      this.signedIn.set(true);
    } catch {
      this.status.set('signInFailed');
      return;
    }
    this.status.set('loading');
    try {
      const account = await firstValueFrom(this.http.get<Account>('/api/me'));
      this.tenants.set(await firstValueFrom(this.http.get<Tenant[]>('/api/tenants')));
      this.form.setValue({ username: account.username, firstName: account.firstName ?? '',
        lastName: account.lastName ?? '', email: account.email ?? '', jobTitle: account.jobTitle ?? '',
        notes: account.notes ?? '', tenantId: account.tenantId, administrator: account.roles.includes('SYSTEM_ADMINISTRATOR') });
      this.account.set(account);
      this.status.set(null);
    } catch (error) {
      this.showError(error, 'loadFailed');
    }
  }

  private showError(error: unknown, fallback: AccountStatus): void {
    if (error instanceof HttpErrorResponse && error.status === 403) {
      this.account.set(null);
      this.status.set('forbidden');
    } else { this.status.set(fallback); }
  }
}
