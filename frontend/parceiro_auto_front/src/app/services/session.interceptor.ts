import { HttpInterceptorFn } from '@angular/common/http';
import { environment } from '../../environments/environment';

export const sessionInterceptor: HttpInterceptorFn = (request, next) => {
  return next(request.url.startsWith(environment.apiUrl)
    ? request.clone({ withCredentials: true })
    : request);
};
