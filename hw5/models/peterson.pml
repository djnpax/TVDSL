/* HW5. Peterson's mutual exclusion, 2 processes.
 *
 * Main model for Spin. Asynchronous interleaving semantics, with two
 * `active` processes P0 and P1.
 *
 * State per process: REM -> WANT -> WAIT -> CS -> REM.
 *   WANT: set flag[me] := 1, set turn := other.
 *   WAIT: spin until (!flag[other] || turn == me), then enter CS.
 *   CS:   critical section; on exit set flag[me] := 0.
 *
 * Variables
 *   pc   : array of {REM, WANT, WAIT, CS} per process
 *   flag : array of byte per process
 *   turn : byte (0 or 1)
 *
 * The "want -> wait" transition and the "cs -> rem" transition are made
 * atomic so that flag/turn updates are observable to the other process
 * only after the full state change. This matches the NuSMV model's
 * `next(...)` semantics, where each assignment is a single step.
 */

mtype = { REM, WANT, WAIT, CS }

byte pc[2]
byte flag[2]
byte turn

#define cs0   (pc[0] == CS)
#define cs1   (pc[1] == CS)
#define want0 (pc[0] == WANT)
#define wait0 (pc[0] == WAIT)

inline enter(me, other)
{
    pc[me] = WANT
    atomic {
        flag[me] = 1
        turn = other
        pc[me] = WAIT
    }
    (flag[other] == 0 || turn == me)   /* blocking guard = busy wait */
    pc[me] = CS
}

inline leave(me)
{
    atomic {
        flag[me] = 0
        pc[me] = REM
    }
}

active[2] proctype P()
{
    byte me = _pid
    byte other = 1 - me
    do
    :: enter(me, other)
       leave(me)
    od
}

/* LTL properties. Same six properties as in peterson.smv (without the
 * CTL formula — Spin does not handle CTL). See REPORT.md for the
 * natural-language description of each property.
 */

/* P1 (safety): Mutual exclusion.
 *   G !(cs0 && cs1)
 */
ltl p1  { [] !(cs0 && cs1) }

/* P2 (safety): A process holds its flag while in CS.
 *   G (cs0 -> flag[0] == 1)
 */
ltl p2a { [] (cs0 -> flag[0] == 1) }
ltl p2b { [] (cs1 -> flag[1] == 1) }

/* P3 (safety): A process holds its flag while in WAIT.
 *   G (wait0 -> flag[0] == 1)
 */
ltl p3  { [] (wait0 -> flag[0] == 1) }

/* P4 (liveness): Deadlock-freedom.
 *   G F (cs0 || cs1)
 */
ltl p4  { [] <> (cs0 || cs1) }

/* P5 (liveness): Starvation-freedom for P0.
 *   G (want0 -> F cs0)
 * Requires weak fairness on the execution of P0 (`-f` flag of pan).
 */
ltl p5  { [] (want0 -> <> cs0) }
