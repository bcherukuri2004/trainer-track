# TrainerTrack: user guide

TrainerTrack records when and where trainers work. Trainers use it on their phone to clock in and out.
Administrators use it on a computer to manage people and locations and review clock records.

---

## For trainers

### Before your first session
1. Open the TrainerTrack link your administrator sent you, on your phone, and sign in with the email
   and temporary password they gave you.
2. Go to **Account** and change your password.
3. Optional but handy: add TrainerTrack to your home screen.
   - **Android (Chrome):** menu ⋮ → *Add to Home screen*.
   - **iPhone (Safari):** Share → *Add to Home Screen*.
4. When your phone asks, **allow location** for TrainerTrack. Clock-in needs a GPS fix; clock-out
   will still complete if a fix is unavailable.

### Clocking in
The administrator configures work locations in advance. You do not choose a branch.

Tap **Clock in**. TrainerTrack captures your GPS location and the server time, then associates the
record with the nearest active configured location. You can lock your phone; the clock keeps running
on the server. If the location is far from the nearest configured location or GPS is imprecise, the
clock-in still succeeds and is marked for administrator review.

### Clocking out
Tap **Clock out**. TrainerTrack records the current GPS fix and server time. Clock-out always
completes even if location is unavailable; the record is flagged for review if it needs attention.
You may clock in again at another location later that day. If you forget to clock out, it closes
automatically after 12 hours and is flagged. Administrators cannot manually change clock times or
GPS readings.

### If something goes wrong
| You see | What to do |
|---|---|
| *You're offline* banner | Reconnect. Nothing is lost; try again once the banner disappears. |
| *Your sign-in expired* | Sign in again. Any session you started is still running. |
| *Too many failed attempts* | Wait 15 minutes before signing in again, or ask your administrator. |

Your **History** tab lists all your past clock records.

---

### Face clock-in (required)
You clock in by showing your face, so set it up once before your first clock-in (the Today screen
sends you there with **Set up face clock-in**). On **Account**, tick the consent box and tap **Set up face clock-in**, then look at the camera and tap
**Save my face**. From then on, the Today screen shows **Clock in with face** / **Clock out with face**. Your
photo stays on your phone; only a face fingerprint is saved, and **Delete my face data** removes it (you then need to set it up again before clocking in).

### Your plan
If your administrator has scheduled you, the Today screen shows **Your plan**: which branch to go to, the
time and topic, any note (for example a room number), and a **Directions** link. Below it are your next two
weeks. Clocking in at the planned branch ticks it off. If plans change on the day you can still clock in
elsewhere; your administrator will just see it marked for review.

## For administrators

### Daily view
**Dashboard** shows who is training right now (updates every 30 seconds), today's numbers, and the
latest sessions and checks. Red or amber numbers deserve a look.

### Setting up
- **Schedule → Schedule a trainer.** Pick the trainer, branch and date, and optionally a time, topic and a
  note they'll see (room, contact person). Statuses: *Upcoming*, *Today*, *Done* (they clocked in there) and
  *Missed*. Edit or cancel anything not yet done; every change appears in Change history.
- **Branches → Add branch.** Enter each work location's exact coordinates (open Google Maps,
  right-click the building, copy the two numbers) and an allowed radius. Trainers are matched
  automatically to the nearest active location from their clock-event GPS; they do not choose one.
- **Trainers → Add trainer**, or **Import CSV** to add many at once. Start from **Download template**.
  Leave the password column empty and TrainerTrack creates temporary passwords. Download them right
  away, because they're shown only once.
- **Administrators.** Add at least one other administrator so you're never locked out. You can't
  deactivate yourself, and the last active administrator can't be deactivated.

### Reviewing
- **Sessions.** Filter by trainer, location, date or **Flagged only**. *Details* shows clock-in/out
  times, GPS positions, accuracy, and the nearest matched location. Mark a completed record reviewed
  or flag it for follow-up with a reason. Original clock timestamps and GPS readings cannot be edited.
  Records forgotten past the time limit are closed automatically and flagged.
- **Verification log.** GPS readings at clock-in/out, including failed or imprecise results. Many
  out-of-radius records may indicate a misplaced location pin, a radius that's too tight, or clocking
  at an unconfigured location.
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
| Verifications | GPS clock event |

### Good habits
- Review pending or flagged records on the Sessions page regularly.
- Deactivate trainers who leave; their history stays intact.
