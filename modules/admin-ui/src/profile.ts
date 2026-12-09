import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { roles, type Account, type Tenant } from 'away-days-ui-commons';
import { firstValueFrom } from 'rxjs';
import { LanguageService, type AccountStatus } from './language';
import { changePassword, initializeSession, signOut } from './session';

@Component({
  selector: 'ad-account', imports: [ReactiveFormsModule], templateUrl: './profile.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccountPage {
  private readonly httpClient = inject(HttpClient);
  private readonly nonNullableFormBuilder = inject(NonNullableFormBuilder);
  protected readonly languageService = inject(LanguageService);
  protected readonly text = this.languageService.text;
  protected readonly form = this.nonNullableFormBuilder.group({
    username: ['', Validators.required], firstName: '', lastName: '', email: ['', Validators.email],
    jobTitle: '', notes: '', tenantId: ['', Validators.required],
    roles: this.nonNullableFormBuilder.record<boolean>(Object.fromEntries(roles.map(role => [role, false]))),
  });
  protected readonly account = signal<Account | null>(null);
  private readonly tenants = signal<readonly Tenant[]>([]);
  private readonly managesAllAccounts = computed(() =>
    this.account()?.privileges.includes('MANAGE_NON_TENANT_ACCOUNTS'));
  protected readonly availableRoles = computed(() => this.managesAllAccounts()
    ? roles : roles.filter(role => role !== 'SYSTEM_ADMINISTRATOR'));
  protected readonly availableTenants = computed(() => this.managesAllAccounts()
    ? this.tenants() : this.tenants().filter(tenant => tenant.id === this.account()?.tenantId));
  protected readonly status = signal<AccountStatus | null>('opening');
  protected readonly signedIn = signal(false);
  protected readonly busy = signal(false);
  protected readonly signOut = signOut;

  constructor() { void this.load(); }

  protected changePassword(): Promise<void> {
    return changePassword(this.languageService.current());
  }

  protected async save(): Promise<void> {
    if (this.busy() || this.form.invalid) return;
    const account = this.account();
    if (!account) return;
    const { roles: selected, ...fields } = this.form.getRawValue();
    this.busy.set(true);
    this.status.set('saving');
    try {
      const updated = await firstValueFrom(this.httpClient.put<Account>('/api/accounts/' + account.id, {
        ...fields, email: fields.email || null, roles: this.availableRoles().filter(role => selected[role]),
      }));
      if (!updated.privileges.includes('MANAGE_TENANT_ACCOUNTS')) {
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
      await initializeSession(this.languageService);
      this.signedIn.set(true);
    } catch {
      this.status.set('signInFailed');
      return;
    }
    this.status.set('loading');
    try {
      const account = await firstValueFrom(this.httpClient.get<Account>('/api/me'));
      this.tenants.set(await firstValueFrom(this.httpClient.get<Tenant[]>('/api/tenants')));
      this.form.setValue({
        username: account.username, firstName: account.firstName ?? '',
        lastName: account.lastName ?? '', email: account.email ?? '', jobTitle: account.jobTitle ?? '',
        notes: account.notes ?? '', tenantId: account.tenantId,
        roles: Object.fromEntries(roles.map(role => [role, account.roles.includes(role)])),
      });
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
