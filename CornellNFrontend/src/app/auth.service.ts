import { Injectable, inject, PLATFORM_ID } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface SignupRequest {
  username: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface UserInfo {
  id: number;
  username: string;
  email: string;
  provider: string;
}

export interface JwtResponse {
  accessToken: string;
  tokenType: string;
  user: UserInfo;
}

const TOKEN_KEY = 'cornelln_token';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http       = inject(HttpClient);
  private platformId = inject(PLATFORM_ID);

  /** POST /api/auth/signup */
  signup(request: SignupRequest): Observable<JwtResponse> {
    return this.http.post<JwtResponse>('/api/auth/signup', request);
  }

  /** POST /api/auth/login */
  login(request: LoginRequest): Observable<JwtResponse> {
    return this.http.post<JwtResponse>('/api/auth/login', request);
  }

  /** POST /api/auth/logout */
  logout(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', {}, {
      headers: { Authorization: `Bearer ${this.getToken()}` }
    });
  }

  /** GET /api/auth/me – returns the current user using the stored JWT */
  getMe(): Observable<UserInfo> {
    return this.http.get<UserInfo>('/api/auth/me', {
      headers: { Authorization: `Bearer ${this.getToken()}` }
    });
  }

  /** Redirect to Spring's OAuth2 authorization endpoint for Google */
  loginWithGoogle(): void {
    if (isPlatformBrowser(this.platformId)) {
      window.location.href = '/oauth2/authorization/google';
    }
  }

  /** Redirect to Spring's OAuth2 authorization endpoint for GitHub */
  loginWithGitHub(): void {
    if (isPlatformBrowser(this.platformId)) {
      window.location.href = '/oauth2/authorization/github';
    }
  }

  saveToken(token: string): void {
    localStorage.setItem(TOKEN_KEY, token);
  }

  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  clearToken(): void {
    localStorage.removeItem(TOKEN_KEY);
  }

  isLoggedIn(): boolean {
    return !!this.getToken();
  }
}
