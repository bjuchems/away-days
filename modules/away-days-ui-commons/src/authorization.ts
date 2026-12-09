export const roles = [
  'SYSTEM_ADMINISTRATOR', 'TENANT_ADMINISTRATOR', 'TENANT_LEAVE_MANAGER',
  'TENANT_LEAVE_APPLICANT', 'TENANT_LEAVE_SELF_MANAGER',
] as const;

export type Role = typeof roles[number];

export type Privilege =
  | 'CREATE_DELETE_TENANTS' | 'MANAGE_HOLIDAY_TEMPLATES' | 'ASSIGN_HOLIDAY_TEMPLATE'
  | 'MANAGE_NON_TENANT_ACCOUNTS' | 'MANAGE_TENANT_ACCOUNTS' | 'MODIFY_TENANT_SETTINGS'
  | 'CREATE_VIEW_OWN_LEAVE_REQUESTS' | 'DECIDE_OTHER_LEAVE_REQUESTS' | 'DECIDE_OWN_LEAVE_REQUESTS'
  | 'VIEW_ALL_LEAVE_REQUESTS' | 'VIEW_ACCEPTED_LEAVE_AND_SUMMARIES';

export interface Tenant { readonly id: string; readonly name: string; }

export interface Account {
  readonly id: string;
  readonly username: string;
  readonly firstName: string | null;
  readonly lastName: string | null;
  readonly email: string | null;
  readonly jobTitle: string | null;
  readonly notes: string | null;
  readonly tenantId: string;
  readonly roles: readonly Role[];
  readonly privileges: readonly Privilege[];
}
