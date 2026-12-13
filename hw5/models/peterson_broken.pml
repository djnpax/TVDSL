/* HW5. Peterson's mutual exclusion — BROKEN variant for Spin.
 *
 * Same as peterson.pml, but `enter(me, other)` does NOT execute
 * `turn = other`. With turn left at 0, both processes can pass the
 * wait guard simultaneously while the other's flag is set, because
 * the tie-breaker `turn == me` is true for P0 always (turn==0==me)
 * and the `flag[other]==0` check alone can race against P0 dropping its
 * flag between iterations. This produces a counterexample for P1.
 */

mtype = { REM, WANT, WAIT, CS }

byte pc[2]
byte flag[2]
byte turn

#define cs0   (pc[0] == CS)
#define cs1   (pc[1] == CS)

inline enter(me, other)
{
    pc[me] = WANT
    atomic {
        flag[me] = 1
        /* BUG: missing `turn = other` */
        pc[me] = WAIT
    }
    (flag[other] == 0 || turn == me)   /* blocking guard */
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

/* P1 (safety): Mutual exclusion. Expected to FAIL. */
ltl p1  { [] !(cs0 && cs1) }
