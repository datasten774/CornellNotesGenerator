import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface CornellNoteRequest {
  title: string;
  notes: string;
  keywords: string;
  summary: string;
}

@Injectable({ providedIn: 'root' })
export class NotesService {
  private http = inject(HttpClient);

  /** POST /api/notes/generate — manual text input → PDF blob */
  generate(request: CornellNoteRequest): Observable<Blob> {
    return this.http.post('/api/notes/generate', request, { responseType: 'blob' });
  }

  /** POST /api/notes/ai-generate — upload PDF or image → PDF blob */
  aiGenerate(file: File): Observable<Blob> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post('/api/notes/ai-generate', form, { responseType: 'blob' });
  }
}
