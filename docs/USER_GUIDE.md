# TrainerTrack: user guide

TrainerTrack records when and where training sessions happen. Trainers use it on their phone at the
branch. Administrators use it on a computer to manage people and branches and to see what happened.

---

## For trainers

### Before your first session
1. Open the TrainerTrack link your administrator sent you, on your phone, and sign in with the email
   and temporary password they gave you.
2. Go to **Account** and change your password.
3. Optional but handy: add TrainerTrack to your home screen.
   - **Android (Chrome):** menu ⋮ → *Add to Home screen*.
   - **iPhone (Safari):** Share → *Add to Home Screen*.
4. When your phone asks, **allow location** and **allow the camera** for TrainerTrack. The app can't
   start a session without them.

### Starting a session
You need to be **at the branch**, near its printed TrainerTrack QR code.

1. **Choose your branch** from the list.
2. Tap **Check my location**. You'll see how far you are from the branch and the allowed distance.
   - *"Outside the allowed area"*: move closer to the building and try again.
   - *"Location not precise enough"*: step near a window or outside for a moment, then try again.
3. Tap **Open camera** and point it at the branch QR code. If the camera won't work, tap
   **Enter code instead** and ask your administrator for the typed code.
4. Optionally type what you're teaching, then tap **Start session**.

The screen now shows your **session pass** with a running clock. You can lock your phone; the
session keeps running on the server.

### Ending a session
Tap **End session** while you're still at the branch. TrainerTrack checks your location one last time.
- If you've already left, or location is off, the session still ends but is **flagged** for your
  administrator to look at. That's not a penalty, just a note.
- If you forget to end it, it closes automatically after 12 hours and is flagged.

### If something goes wrong
| You see | What to do |
|---|---|
| *You're offline* banner | Reconnect. Nothing is lost; try again once the banner disappears. |
| *Your sign-in expired* | Sign in again. Any session you started is still running. |
| *This QR code belongs to a different branch* | Check you chose the right branch in step 1. |
| *This QR code is no longer valid* | The branch has a new code; ask your administrator for the current one. |
| *Too many failed attempts* | Wait 15 minutes before signing in again, or ask your administrator. |

Your **History** tab lists all your past sessions.

---

## For administrators

### Daily view
**Dashboard** shows who is training right now (updates every 30 seconds), today's numbers, and the
latest sessions and checks. Red or amber numbers deserve a look.

### Setting up
- **Branches → Add branch.** Enter the exact location (open Google Maps, right-click the building,
  copy the two numbers) and an allowed radius. 100–200 m suits most buildings; widen it if trainers
  in the building keep failing the location check.
- **Branches → QR code → Print.** Put the printed code where trainers teach. If a photo of it
  leaks, use **Issue new code**: the old print stops working immediately.
- **Trainers → Add trainer**, or **Import CSV** to add many at once. Start from **Download template**.
  Leave the password column empty and TrainerTrack creates temporary passwords. Download them right
  away, because they're shown only once.
- **Administrators.** Add at least one other administrator so you're never locked out. You can't
  deactivate yourself, and the last active administrator can't be deactivated.

### Reviewing
- **Sessions.** Filter by trainer, branch, date or **Flagged only**. *Details* shows where the trainer
  started and ended. *Close* ends a session someone forgot to stop.
- **Verification log.** Every location and QR check, including failures. Many failures from one trainer
  can mean a misplaced branch pin, a radius that's too tight, or someone trying to start remotely.
- **Sign-in activity.** Sign-ins, sign-outs and failed attempts.
- **Change history.** Every change any administrator made (and automatic ones), with before/after
  values. It can't be edited or deleted.

### Reports
Pick a report and a date range, check the preview, then **Download Excel** or **Download CSV**.
| Report | One row per |
|---|---|
| Daily summary | day |
| Sessions | session |
| Trainer activity | trainer |
| Branch activity | branch |
| Verifications | location/QR check |

### Good habits
- Look at **Flagged only** on the Sessions page once a week.
- Issue new branch QR codes every few months, or whenever a trainer leaves.
- Deactivate trainers who leave; their history stays intact.
