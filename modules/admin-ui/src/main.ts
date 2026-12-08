import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { AccountPage } from './profile';
import { apiAccess } from './session';

void bootstrapApplication(AccountPage, { providers: [provideHttpClient(withInterceptors([apiAccess]))] });
