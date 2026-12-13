# HW5. Темпоральные спецификации и проверка моделей

Проверка свойств безопасности и живости для алгоритма взаимного
исключения Петерсона (2 процесса) с помощью **NuSMV 2.7.1** (основной
инструмент, BDD + CTL) и **Spin 6.5.1** (A/B-сравнение, LTL через never
claims). Модель — из материала P08 (недели 9–12): Peterson's mutual
exclusion protocol.

## Что сделано (по пунктам ТЗ)

1. **Модель**: Peterson 2-process mutual exclusion.
   - `models/peterson.smv` — NuSMV-версия с асинхронной чередующейся
     семантикой, `FAIRNESS running = p0`/`FAIRNESS running = p1` для
     слабой справедливости.
   - `models/peterson.pml` — Promela-версия для Spin: два `active[2]`
     процесса P0/P1, atomic-блоки для шагов `want→wait` и `cs→rem`.
2. **Свойства** (см. `REPORT.md`, §3): 6 LTL (3 safety + 2 liveness + 1
   safety-дополнение) + 2 CTL-формулы в NuSMV (включая обязательную
   CTL `AG (pc0 = want -> AF pc0 = cs)`).
3. **A/B-сравнение**: те же 6 LTL-свойств проверены и в NuSMV, и в Spin;
   CTL — только в NuSMV (Spin CTL не поддерживает).
4. **Контрпримеры**: сломанная Peterson-модель
   (`models/peterson_broken.{smv,pml}` — без обновления `turn`) даёт
   контрпример к P1 (взаимное исключение) в обоих инструментах.
5. **Опции/справедливость**: эксперимент с `-f` (weak fairness) в Spin —
   без `-f` P5 (starvation-freedom) ложно (контрпример — acceptance
   cycle), с `-f` — истинно.

## Состав репозитория

```
hw5/
  models/
    peterson.smv          # NuSMV: корректная модель + 6 LTL + 2 CTL
    peterson.pml          # Spin: корректная модель + 6 LTL
    peterson_broken.smv   # NuSMV: сломанная (без turn=other), 1 LTL
    peterson_broken.pml   # Spin: сломанная, 1 LTL
  scripts/
    run.sh                # все запуски NuSMV + Spin, логи в logs/
  logs/                   # все логи проверок и трассы контрпримеров
  README.md
  REPORT.md
```

## Запуск

Требуются `spin` (6.5.x) и `NuSMV` (2.7.x) на `PATH`. В sandbox они в
`/tmp/spin` и `/tmp/NuSMV-2.7.1-linux64/bin/NuSMV` (с симлинком
`/tmp/libedit.so.0 → /usr/lib/x86_64-linux-gnu/libedit.so.2`).

```
cd hw5
bash scripts/run.sh        # все проверки, логи в logs/
```

или вручную:

```
NuSMV models/peterson.smv
NuSMV models/peterson_broken.smv

cd models
spin -a peterson.pml
gcc -O2 -o pan pan.c
./pan -a -N p1
./pan -a -N p4
./pan -a -f -N p5     # со слабой справедливостью
```

## Сводка результатов

| #  | Свойство                                          | Формула (LTL/CTL)                                    | NuSMV | Spin (-f) | Spin (no -f) |
|----|---------------------------------------------------|------------------------------------------------------|-------|-----------|--------------|
| P1 | Взаимное исключение (safety)                      | `G !(cs0 && cs1)`                                    | TRUE  | TRUE      | TRUE         |
| P2a| Флаг P0 выставлен в CS (safety)                   | `G (cs0 -> flag[0]=1)`                               | TRUE  | TRUE      | TRUE         |
| P2b| Флаг P1 выставлен в CS (safety)                   | `G (cs1 -> flag[1]=1)`                               | TRUE  | TRUE      | TRUE         |
| P3 | Флаг P0 выставлен в WAIT (safety)                 | `G (wait0 -> flag[0]=1)`                             | TRUE  | TRUE      | TRUE         |
| P4 | Deadlock-freedom (liveness)                       | `G F (cs0 || cs1)`                                   | TRUE  | TRUE      | TRUE         |
| P5 | Starvation-freedom для P0 (liveness)              | `G (want0 -> F cs0)`                                 | TRUE  | TRUE      | **FALSE** (CE) |
| P6 | CTL: AG (want0 -> AF cs0)                         | `AG (pc0 = want -> AF pc0 = cs)`                     | TRUE  | n/a       | n/a          |
| P6b| CTL: AG EF (cs0)                                  | `AG EF (pc0 = cs)`                                   | TRUE  | n/a       | n/a          |

CE = counterexample. Подробности — в `REPORT.md`, §4.

| Сломанная модель | P1 (mutual exclusion) |
|------------------|-----------------------|
| NuSMV `peterson_broken.smv` | **FALSE**, контрпример (state 1.7: `pc0=cs & pc1=cs`) |
| Spin `peterson_broken.pml`  | **FALSE**, контрпример (trail `spin_peterson_broken_p1.trail.txt`) |

## A/B сравнение NuSMV vs Spin

| Критерий                  | NuSMV 2.7.1                       | Spin 6.5.1                          |
|---------------------------|-----------------------------------|-------------------------------------|
| Подход                    | Symbolic BDD                      | Explicit-state DFS                  |
| Размер state-vector       | неявный (BDD)                     | 48 байт                             |
| Число состояний (safety)  | неявно                            | 38 (P1) / 44 (P4)                   |
| Память                    | <1 MB                             | 129 MB (hash table 128 MB)          |
| Время                     | <1 с                              | <1 с                                |
| LTL                       | ✓ (`LTLSPEC`)                     | ✓ (`ltl` declarations + never claim)|
| CTL                       | ✓ (`SPEC`)                        | ✗                                   |
| Fairness                  | `FAIRNESS` declarations           | `-f` flag pan                       |
| POR (partial order)       | не применяется                    | включён по умолчанию                |
| Понятность трассы         | текстовая печать состояний        | replay через `spin -t -p`           |

Полные логи: `logs/nusmv_*.log`, `logs/spin_*.log`, `logs/*.trail.txt`.
