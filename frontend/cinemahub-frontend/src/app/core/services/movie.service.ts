import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, finalize, of, shareReplay, tap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AddGenreRequest, ChangeMovieStatusRequest, CreateMovieRequest, Genre, Movie, MovieStatus, UpdateMovieRequest } from '../models/movie.model';

@Injectable({ providedIn: 'root' })
export class MovieService {
  private http = inject(HttpClient);
  private baseUrl = `${environment.apiUrl}/movies`;
  private readonly catalogTtlMs = 30_000;
  private readonly catalogCache = new Map<string, { movies: Movie[]; expiresAt: number }>();
  private readonly catalogRequests = new Map<string, Observable<Movie[]>>();
  
  // Sin status trae todas las películas; con status filtra (ACTIVE, COMING_SOON, etc.).
  findAll(status?: MovieStatus): Observable<Movie[]> {
    const cacheKey = status ?? 'ALL';
    const cached = this.catalogCache.get(cacheKey);
    if (cached && cached.expiresAt > Date.now()) return of(cached.movies);

    const pending = this.catalogRequests.get(cacheKey);
    if (pending) return pending;

    const params = status ? new HttpParams().set('status', status) : undefined;
    let request: Observable<Movie[]>;
    request = this.http.get<Movie[]>(this.baseUrl, { params }).pipe(
      tap(movies => this.catalogCache.set(cacheKey, {
        movies,
        expiresAt: Date.now() + this.catalogTtlMs
      })),
      finalize(() => this.catalogRequests.delete(cacheKey)),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    this.catalogRequests.set(cacheKey, request);
    return request;
  }

  findById(id: number): Observable<Movie> {
    return this.http.get<Movie>(`${this.baseUrl}/${id}`);
  }

  create(request: CreateMovieRequest): Observable<Movie> {
    return this.http.post<Movie>(this.baseUrl, request).pipe(tap(() => this.invalidateCatalog()));
  }

  changeStatus(id: number, request: ChangeMovieStatusRequest): Observable<Movie> {
    return this.http.patch<Movie>(`${this.baseUrl}/${id}/status`, request)
      .pipe(tap(() => this.invalidateCatalog()));
  }

  findGenres(id: number): Observable<Genre[]> {
    return this.http.get<Genre[]>(`${this.baseUrl}/${id}/genres`);
  }

  addGenre(id: number, request: AddGenreRequest): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/${id}/genres`, request);
  }

  removeGenre(id: number, genreId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}/genres/${genreId}`);
  }

  update(id: number, request: UpdateMovieRequest): Observable<Movie> {
    return this.http.put<Movie>(`${this.baseUrl}/${id}`, request)
      .pipe(tap(() => this.invalidateCatalog()));
  }

  private invalidateCatalog(): void {
    this.catalogCache.clear();
  }
}

