import { Component, OnInit, OnDestroy, inject, signal, PLATFORM_ID } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { NotesService } from './notes.service';
import { AuthService, UserInfo } from './auth.service';

const LOADING_STEPS = [
  'Uploading your file…',
  'AI is reading the content…',
  'Extracting key concepts…',
  'Building Cornell Notes structure…',
  'Generating PDF…',
];

@Component({
  selector: 'app-root',
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App implements OnInit, OnDestroy {
  private sanitizer   = inject(DomSanitizer);
  private notesService = inject(NotesService);
  private authService  = inject(AuthService);
  private platformId   = inject(PLATFORM_ID);

  // ── Notes state ───────────────────────────────────────────────────────────
  fileUrl       = signal<SafeResourceUrl | null>(null);
  fileType      = signal<'pdf' | 'image' | null>(null);
  fileName      = signal<string>('');
  isLoading     = signal<boolean>(false);
  isSuccess     = signal<boolean>(false);
  isDragging    = signal<boolean>(false);
  statusMessage = signal<string>(LOADING_STEPS[0]);
  errorMessage  = signal<string | null>(null);

  private rawObjectUrl: string | null = null;
  private selectedFile: File | null = null;
  private stepInterval: ReturnType<typeof setInterval> | null = null;

  // ── Auth state ────────────────────────────────────────────────────────────
  currentUser   = signal<UserInfo | null>(null);
  authModalOpen = signal<boolean>(false);
  authMode      = signal<'login' | 'signup'>('login');
  authLoading   = signal<boolean>(false);
  authError     = signal<string | null>(null);

  // ── Lifecycle ─────────────────────────────────────────────────────────────

  ngOnInit(): void {
    if (!isPlatformBrowser(this.platformId)) return;

    // Pick up JWT issued after an OAuth2 redirect (?token=...)
    const params = new URLSearchParams(window.location.search);
    const oauthToken = params.get('token');
    if (oauthToken) {
      this.authService.saveToken(oauthToken);
      window.history.replaceState({}, '', window.location.pathname);
    }

    // Restore session from localStorage
    if (this.authService.isLoggedIn()) {
      this.loadCurrentUser();
    }
  }

  private loadCurrentUser(): void {
    this.authService.getMe().subscribe({
      next: (user) => this.currentUser.set(user),
      error: () => {
        this.authService.clearToken();
        this.currentUser.set(null);
      }
    });
  }

  // ── Auth actions ──────────────────────────────────────────────────────────

  openLogin(): void {
    this.authMode.set('login');
    this.authError.set(null);
    this.authModalOpen.set(true);
  }

  openSignup(): void {
    this.authMode.set('signup');
    this.authError.set(null);
    this.authModalOpen.set(true);
  }

  closeModal(): void {
    this.authModalOpen.set(false);
    this.authError.set(null);
  }

  switchMode(): void {
    this.authMode.update(m => m === 'login' ? 'signup' : 'login');
    this.authError.set(null);
  }

  submitLogin(email: string, password: string): void {
    if (!email || !password) return;
    this.authLoading.set(true);
    this.authError.set(null);

    this.authService.login({ email, password }).subscribe({
      next: (res) => {
        this.authService.saveToken(res.accessToken);
        this.currentUser.set(res.user);
        this.authLoading.set(false);
        this.closeModal();
      },
      error: (err) => {
        this.authLoading.set(false);
        this.authError.set(
          err.status === 401 ? 'Invalid email or password.' : 'Login failed. Please try again.'
        );
      }
    });
  }

  submitSignup(username: string, email: string, password: string): void {
    if (!username || !email || !password) return;
    this.authLoading.set(true);
    this.authError.set(null);

    this.authService.signup({ username, email, password }).subscribe({
      next: (res) => {
        this.authService.saveToken(res.accessToken);
        this.currentUser.set(res.user);
        this.authLoading.set(false);
        this.closeModal();
      },
      error: (err) => {
        this.authLoading.set(false);
        const msg = err.error?.message ?? err.error?.error;
        this.authError.set(msg ?? 'Sign up failed. Please try again.');
      }
    });
  }

  signOut(): void {
    this.authService.logout().subscribe({ error: () => {} });
    this.authService.clearToken();
    this.currentUser.set(null);
  }

  loginWithGoogle(): void { this.authService.loginWithGoogle(); }
  loginWithGitHub(): void { this.authService.loginWithGitHub(); }

  // ── File loading ──────────────────────────────────────────────────────────

  onFileSelected(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (file) this.loadFile(file);
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(false);
    const file = event.dataTransfer?.files[0];
    if (file) this.loadFile(file);
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(true);
  }

  onDragLeave(): void {
    this.isDragging.set(false);
  }

  private loadFile(file: File): void {
    if (this.rawObjectUrl) URL.revokeObjectURL(this.rawObjectUrl);
    this.rawObjectUrl = URL.createObjectURL(file);
    this.selectedFile = file;
    this.fileName.set(file.name);
    this.isSuccess.set(false);
    this.errorMessage.set(null);

    const safeUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.rawObjectUrl);
    this.fileType.set(
      file.type === 'application/pdf' ? 'pdf' :
      file.type.startsWith('image/')  ? 'image' : null
    );
    this.fileUrl.set(safeUrl);
  }

  // ── Generate ──────────────────────────────────────────────────────────────

  generateNotes(): void {
    if (!this.selectedFile) return;

    this.isLoading.set(true);
    this.isSuccess.set(false);
    this.errorMessage.set(null);
    this.startStatusCycle();

    this.notesService.aiGenerate(this.selectedFile).subscribe({
      next: (blob) => {
        this.stopStatusCycle();
        const url = URL.createObjectURL(blob);
        const a   = document.createElement('a');
        a.href     = url;
        a.download = this.fileName().replace(/\.[^.]+$/, '') + '_cornell.pdf';
        a.click();
        URL.revokeObjectURL(url);
        this.isLoading.set(false);
        this.isSuccess.set(true);
      },
      error: (err) => {
        this.stopStatusCycle();
        this.isLoading.set(false);
        const blob: Blob | undefined = err?.error;
        if (blob instanceof Blob && blob.type.includes('json')) {
          blob.text().then(text => {
            try {
              const body = JSON.parse(text);
              this.errorMessage.set(body.error ?? 'Generation failed.');
            } catch {
              this.errorMessage.set('Generation failed.');
            }
          });
        } else {
          this.errorMessage.set('Generation failed. Check that the API key is set and the file is a valid PDF or image.');
        }
      }
    });
  }

  clearFile(): void {
    if (this.rawObjectUrl) {
      URL.revokeObjectURL(this.rawObjectUrl);
      this.rawObjectUrl = null;
    }
    this.selectedFile = null;
    this.fileUrl.set(null);
    this.fileType.set(null);
    this.fileName.set('');
    this.errorMessage.set(null);
    this.isSuccess.set(false);
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private startStatusCycle(): void {
    let i = 0;
    this.statusMessage.set(LOADING_STEPS[0]);
    this.stepInterval = setInterval(() => {
      i = (i + 1) % LOADING_STEPS.length;
      this.statusMessage.set(LOADING_STEPS[i]);
    }, 3500);
  }

  private stopStatusCycle(): void {
    if (this.stepInterval !== null) {
      clearInterval(this.stepInterval);
      this.stepInterval = null;
    }
  }

  ngOnDestroy(): void {
    this.stopStatusCycle();
    if (this.rawObjectUrl) URL.revokeObjectURL(this.rawObjectUrl);
  }
}
