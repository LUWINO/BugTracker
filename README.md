# Bug Tracker (offline-first)

An Android issue tracker that lets a team create, read, update and delete bug tickets
while offline and synchronises with a REST backend when the device is back online.

## Stack
- **Kotlin + Jetpack Compose** UI
- **Room**: local database, the single source of truth
- **Retrofit + Gson**: REST client
- **WorkManager**: background sync with network constraint and exponential backoff
- **ViewModel + SavedStateHandle**: draft preservation across rotation and process death

## Architecture
```
Compose screens ──> ViewModels ──> IssueRepository ──> IssueDao (Room)
                                        │
                                        └──> IssueApi (Retrofit) <── SyncWorker (WorkManager)
```

| Package | Contents |
|---|---|
| `data.local` | `Issue` entity, `IssueDao`, `AppDatabase` |
| `data.remote` | `IssueApi`, `IssueDto` + mappers, `ApiClient` |
| `data` | `IssueRepository` (CRUD + sync), generic `Outcome<T>` / `SyncError`, `SyncPrefs` |
| `sync` | `SyncWorker` |
| `ui` | List and edit screens and their ViewModels |

### Schema: `issues`
| Column | Type | Notes |
|---|---|---|
| id | TEXT PK | client-generated UUID |
| title, description | TEXT | |
| priority | TEXT | LOW / MEDIUM / HIGH / CRITICAL |
| status | TEXT | OPEN / IN_PROGRESS / RESOLVED / CLOSED |
| createdAt, updatedAt | INTEGER | epoch millis |
| syncState | TEXT | SYNCED / PENDING / DELETED / FAILED |
| syncError | TEXT? | reason the server rejected the change |

### Sync
1. **Push**: every `PENDING` row is sent with `PUT /issues/{id}`, every `DELETED` tombstone with `DELETE /issues/{id}`.
2. **Pull**: `GET /issues?since=<revision>` returns changes from other devices (including deletions), applied with last-write-wins.
3. Network errors and 5xx responses are retried by WorkManager (exponential backoff, up to 5 attempts).
   4xx responses mark the row `FAILED` so it is not retried forever; the user can fix it and tap *Retry sync*.

## Running it
1. Start the mock backend on your computer (Python 3, no dependencies):
   ```
   python server/mock_server.py                 # normal
   python server/mock_server.py --fail-rate 0.5 # 50% of requests return 503, to watch retries
   ```
2. Run the app on an Android emulator from Android Studio. The emulator reaches the
   server at `http://10.0.2.2:8080/` (see `API_BASE_URL` in `app/build.gradle.kts`).
3. Try it: turn on airplane mode, create/edit/delete issues, rotate the screen
   mid-edit, then turn the network back on and watch the banner sync.

## Git workflow
- `main`: stable, tagged releases (`v1.0`, `v1.1`)
- `feature/*`: one branch per feature, merged with `--no-ff`
- `hotfix/*`: branched from a release tag for urgent fixes, merged back and re-tagged
