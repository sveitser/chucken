/-!
# How studying works

The rules of studying, exact enough to run and to prove things about. Read the definitions to know what the app does, and the theorems
to know what you can count on. `Session.kt` and `Fading.kt` do the same in the apps, and `StudyModelTest.kt` compares them with this.

A card with Cantonese in front fades: everything shows at first, and with every right answer less of it, until only the sound is left.
Whoever understands it then has learned it.

To change a rule: change it here, see which theorems no longer hold and whether that is wanted, and only then change the apps.
-/

/-! ## How far a card has faded

The only setting is after how many right answers a card is sound only, `n`. Never is `none`, and `n = 0` is sound only from the start.

The level of a card is not stored. It follows from the answers, oldest first, so devices that know the same answers agree on it, and
another setting applies to all cards at once. From `0` to `n` it says how much is hidden, and `n + 1` that the card is learned. -/

/-- A right answer is one level up. A wrong one is one down from what was on screen, which for a learned card is the sound only. -/
def step (n level : Nat) (knew : Bool) : Nat := if knew then min (n + 1) (level + 1) else min level n - 1

def level (n : Nat) (answers : List Bool) : Nat := answers.foldl (step n) 0

def soundOnly (n level : Nat) : Prop := n ≤ level
def learned (n level : Nat) : Prop := level = n + 1

/-- How many of the `length` characters are hidden, and as many of their readings and of their tones. Which ones is random, for each
of the three, and again each time the card comes up. In between it is in proportion, but at least one is hidden and one is not. -/
def hidden (n level length : Nat) : Nat :=
  if n ≤ level then length
  else if level = 0 then 0
  else min (length - 1) (max 1 ((2 * level * length + n) / (2 * n)))

/-- The most days between answers while a card fades. -/
def longestWait : Nat := 4

/-- The day a card is due, last answered on `last`. FSRS wants it on `scheduled`, which would take years until only the sound is left.
Level 0 waits as long as it says: that is a new or missed card, or one from before cards faded, which should not all be due at once. -/
def due (n? : Option Nat) (answers : List Bool) (last scheduled : Nat) : Nat :=
  match n? with
  | none => scheduled
  | some n => if 0 < level n answers ∧ level n answers ≤ n then min scheduled (last + longestWait) else scheduled

/-! ### What holds -/

theorem level_append (n : Nat) (a b : List Bool) : level n (a ++ b) = b.foldl (step n) (level n a) := by simp [level]

theorem level_snoc (n : Nat) (a : List Bool) (k : Bool) : level n (a ++ [k]) = step n (level n a) k := by simp [level]

theorem step_le (n l : Nat) (k : Bool) (h : l ≤ n + 1) : step n l k ≤ n + 1 := by
  cases k <;> simp [step] <;> omega

theorem foldl_le (n : Nat) (a : List Bool) : ∀ l, l ≤ n + 1 → a.foldl (step n) l ≤ n + 1 := by
  induction a with
  | nil => exact fun _ h => h
  | cons k a ih => exact fun l h => ih _ (step_le n l k h)

theorem level_le (n : Nat) (a : List Bool) : level n a ≤ n + 1 := foldl_le n a 0 (Nat.zero_le _)

theorem foldl_count (n : Nat) (a : List Bool) : ∀ l, a.foldl (step n) l ≤ l + a.count true := by
  induction a with
  | nil => simp
  | cons k a ih =>
    intro l
    have := ih (step n l k)
    cases k <;> simp [step] at this ⊢ <;> omega

/-- **It is never sound only too early**: not before `n` right answers. -/
theorem not_too_early {n : Nat} {a : List Bool} (h : soundOnly n (level n a)) : n ≤ a.count true := by
  have := foldl_count n a 0
  simp only [soundOnly, level] at h
  omega

theorem foldl_right (n m : Nat) : ∀ l, l ≤ n + 1 → (List.replicate m true).foldl (step n) l = min (n + 1) (l + m) := by
  induction m with
  | zero => intro l h; simp; omega
  | succ m ih =>
    intro l h
    simp only [List.replicate_succ, List.foldl_cons]
    rw [ih _ (step_le n l true h)]
    simp [step]; omega

/-- **It gets there**: whatever was before, after `n` right answers in a row a card is sound only … -/
theorem gets_there (n : Nat) (a : List Bool) : soundOnly n (level n (a ++ List.replicate n true)) := by
  rw [soundOnly, level_append, foldl_right n n _ (level_le n a)]; omega

/-- … and with one more it is learned. -/
theorem gets_learned (n : Nat) (a : List Bool) : learned n (level n (a ++ List.replicate (n + 1) true)) := by
  rw [learned, level_append, foldl_right n (n + 1) _ (level_le n a)]; omega

/-- **Learned means understood by the sound alone**: the last answer was right, and nothing was there to read. -/
theorem learned_by_ear {n : Nat} {a : List Bool} (h : learned n (level n a)) :
    ∃ before, a = before ++ [true] ∧ soundOnly n (level n before) := by
  rcases List.eq_nil_or_concat a with rfl | ⟨before, k, rfl⟩
  · simp [learned, level] at h
  · simp only [List.concat_eq_append] at h ⊢
    rw [learned, level_snoc] at h
    cases k
    · simp [step] at h; omega
    · exact ⟨before, rfl, by simp [step] at h; simp [soundOnly]; omega⟩

/-- A new card shows everything, unless it should always be sound only. -/
theorem new_shows_all {n : Nat} (h : 0 < n) (length : Nat) : hidden n 0 length = 0 := by
  simp [hidden]; omega

/-- **Nothing shows exactly when it is sound only.** Before that there is always something to read. -/
theorem all_hidden_iff {n l length : Nat} (h : 0 < length) : hidden n l length = length ↔ soundOnly n l := by
  simp only [hidden, soundOnly]
  split
  · simp_all
  · split <;> omega

theorem hidden_le (n l length : Nat) : hidden n l length ≤ length := by
  simp only [hidden]
  split
  · exact Nat.le_refl _
  · split <;> omega

/-- More levels hide more, or as much where a sentence is too short for a difference. -/
theorem hidden_mono (n length : Nat) {l m : Nat} (h : l ≤ m) : hidden n l length ≤ hidden n m length := by
  by_cases hm : n ≤ m
  · rw [show hidden n m length = length by simp [hidden, hm]]
    exact hidden_le n l length
  · have hl : ¬ n ≤ l := by omega
    simp only [hidden, hm, hl, ite_false]
    by_cases h0 : l = 0
    · simp [h0]
    · have h1 : m ≠ 0 := by omega
      simp only [h0, h1, ite_false]
      have : (2 * l * length + n) / (2 * n) ≤ (2 * m * length + n) / (2 * n) :=
        Nat.div_le_div_right (Nat.add_le_add_right (Nat.mul_le_mul_right _ (Nat.mul_le_mul_left _ h)) _)
      omega

/-- **A right answer never brings anything back.** -/
theorem right_hides {n : Nat} {a : List Bool} (length : Nat) :
    hidden n (level n a) length ≤ hidden n (level n (a ++ [true])) length := by
  apply hidden_mono
  have := level_le n a
  rw [level_snoc]; simp [step]; omega

/-- **A wrong answer never hides more** … -/
theorem wrong_shows {n : Nat} {a : List Bool} (length : Nat) :
    hidden n (level n (a ++ [false])) length ≤ hidden n (level n a) length := by
  apply hidden_mono
  rw [level_snoc]; simp [step]; omega

/-- … and after the sound only, also of a learned card, there is something to read again. -/
theorem wrong_helps {n length : Nat} {a : List Bool} (hn : 0 < n) (hl : 0 < length) :
    hidden n (level n (a ++ [false])) length < length := by
  have hle := hidden_le n (level n (a ++ [false])) length
  have hne : hidden n (level n (a ++ [false])) length ≠ length := by
    rw [Ne, all_hidden_iff hl, soundOnly, level_snoc]; simp [step]; omega
  omega

/-! Days. -/

/-- With "never" all is as it was before cards faded. -/
theorem never_changes_nothing (a : List Bool) (last scheduled : Nat) : due none a last scheduled = scheduled := rfl

/-- **A card never waits longer than FSRS wants**, and is never due before it was answered. -/
theorem due_le (n? : Option Nat) (a : List Bool) (last scheduled : Nat) : due n? a last scheduled ≤ scheduled := by
  unfold due; split
  · exact Nat.le_refl _
  · split <;> omega

theorem due_after (n? : Option Nat) (a : List Bool) {last scheduled : Nat} (h : last ≤ scheduled) : last ≤ due n? a last scheduled := by
  unfold due; split
  · exact h
  · split <;> omega

/-- A fading card comes back within days, also to be heard for the first time. -/
theorem fades_fast {n : Nat} {a : List Bool} (last scheduled : Nat) (h : 0 < level n a) (h' : ¬ learned n (level n a)) :
    due (some n) a last scheduled ≤ last + longestWait := by
  have := level_le n a
  simp only [learned] at h'
  simp only [due]; split <;> omega

/-- Once learned, the waits grow as FSRS wants. -/
theorem learned_waits {n : Nat} {a : List Bool} (last scheduled : Nat) (h : learned n (level n a)) :
    due (some n) a last scheduled = scheduled := by
  simp only [learned] at h
  simp only [due]; split <;> omega

/-- A card without an answer since cards fade keeps its day. -/
theorem old_keeps_day (n? : Option Nat) (last scheduled : Nat) : due n? [] last scheduled = scheduled := by
  cases n? <;> simp [due, level]

/-! ## The cards of a day -/

/-- Of the `cards`, all that are due, and of those never seen, as many as there is still room for. The first part is shuffled.
`due c` is `none` for a new card. -/
def today {α} (perDay introduced day : Nat) (due : α → Option Nat) (cards : List α) : List α :=
  cards.filter (fun c => (due c).any (· ≤ day)) ++ (cards.filter fun c => (due c).isNone).take (perDay - introduced)

/-- **All that is due is asked.** -/
theorem due_is_asked {α} {perDay introduced day : Nat} {dueOn : α → Option Nat} {cards : List α} {c : α} {d : Nat}
    (hc : c ∈ cards) (hd : dueOn c = some d) (h : d ≤ day) : c ∈ today perDay introduced day dueOn cards := by
  simp [today, hc, hd, h]

/-- **Nothing is asked too early**: what is asked is due, or new. -/
theorem asked_is_due {α} {perDay introduced day : Nat} {dueOn : α → Option Nat} {cards : List α} {c : α}
    (h : c ∈ today perDay introduced day dueOn cards) : c ∈ cards ∧ ∀ d, dueOn c = some d → d ≤ day := by
  rcases List.mem_append.1 h with h | h
  · obtain ⟨h, h'⟩ := List.mem_filter.1 h
    exact ⟨h, fun d hd => by simpa [hd] using h'⟩
  · obtain ⟨h, h'⟩ := List.mem_filter.1 (List.mem_of_mem_take h)
    exact ⟨h, fun d hd => by simp [hd] at h'⟩

/-- **Not more new cards than wanted.** -/
theorem few_new {α} {perDay introduced day : Nat} {dueOn : α → Option Nat} {cards : List α} :
    (today perDay introduced day dueOn cards).countP (fun c => (dueOn c).isNone) ≤ perDay - introduced := by
  have h : (cards.filter fun c => (dueOn c).any (· ≤ day)).countP (fun c => (dueOn c).isNone) = 0 := by
    rw [List.countP_eq_zero]
    intro c hc
    have := (List.mem_filter.1 hc).2
    cases h : dueOn c <;> simp_all
  rw [today, List.countP_append, h, Nat.zero_add]
  exact Nat.le_trans List.countP_le_length (by simp; omega)

/-! ## Going through them

The first card is on screen. One that you knew leaves, one that you missed comes back after `repeatAfter` others. -/

def repeatAfter : Nat := 5

def answer {α} (queue : List α) (knew : Bool) : List α :=
  match queue with
  | [] => []
  | card :: rest => if knew then rest else rest.take repeatAfter ++ card :: rest.drop repeatAfter

def answers {α} (queue : List α) (knew : List Bool) : List α := knew.foldl answer queue

/-- **No card gets lost**: a miss only moves it. -/
theorem missed_stays {α} (queue : List α) : (answer queue false).Perm queue := by
  cases queue with
  | nil => exact .refl _
  | cons card rest =>
    simp only [answer]
    exact List.perm_middle.trans (.cons _ (List.Perm.of_eq (List.take_append_drop _ _)))

/-- It comes after five others, or after all if there are fewer. -/
theorem missed_comes_back {α} (card : α) (rest : List α) : (answer (card :: rest) false)[min repeatAfter rest.length]? = some card := by
  simp only [answer, Bool.false_eq_true, ite_false]
  rw [List.getElem?_append_right (by simp)]
  simp

/-- **Every right answer is one card less, and no wrong one adds any**, so what is done and what is left always make the same. -/
theorem done_and_left {α} (knew : List Bool) : ∀ queue : List α, knew.count true ≤ queue.length →
    (answers queue knew).length + knew.count true = queue.length := by
  induction knew with
  | nil => simp [answers]
  | cons k knew ih =>
    intro queue h
    cases k
    · have hl : (answer queue false).length = queue.length := (missed_stays queue).length_eq
      have := ih (answer queue false) (by simp at h; omega)
      simp only [answers, List.foldl_cons] at this ⊢
      simp; omega
    · cases queue with
      | nil => simp at h
      | cons card rest =>
        have := ih rest (by simp at h; omega)
        simp only [answers, List.foldl_cons, answer, ite_true] at this ⊢
        simp; omega

/-! ## Examples, and what does not hold -/

namespace Traps

-- With 3, always right: everything shows, a third of 6 is hidden, two thirds, then all of it.
example : (List.range 4).map (fun k => hidden 3 (level 3 (List.replicate k true)) 6) = [0, 2, 4, 6] := by decide
-- Missed once learned, two thirds are hidden, and one right answer is enough for the sound only.
example : hidden 3 (level 3 [true, true, true, true, false]) 6 = 4 ∧ soundOnly 3 (level 3 [true, true, true, true, false, true]) := by
  simp [hidden, level, step, soundOnly]

/-- If a level counted every right answer, however many are needed, a miss would not help: after ten, one of them does not show. -/
def countingStep (level : Nat) (knew : Bool) : Nat := if knew then level + 1 else level - 1
example : soundOnly 3 ([true, true, true, true, true, true, true, true, true, true, false].foldl countingStep 0) := by
  simp [soundOnly, countingStep]

/-- A lower setting does not always hide more. After 5 right and 3 wrong answers, 3 shows everything and 10 does not. -/
example : hidden 3 (level 3 [true, true, true, true, true, false, false, false]) 10 = 0 ∧
    hidden 10 (level 10 [true, true, true, true, true, false, false, false]) 10 = 2 := by decide

/-- With one character there is nothing in between: it shows until the sound only. -/
example : (List.range 4).map (fun l => hidden 3 l 1) = [0, 0, 0, 1] := by decide

end Traps

#print axioms not_too_early
#print axioms gets_there
#print axioms gets_learned
#print axioms learned_by_ear
#print axioms all_hidden_iff
#print axioms right_hides
#print axioms wrong_shows
#print axioms wrong_helps
#print axioms due_le
#print axioms fades_fast
#print axioms learned_waits
#print axioms due_is_asked
#print axioms asked_is_due
#print axioms few_new
#print axioms missed_stays
#print axioms done_and_left

/-! ## The model as a program

`lean --run Study.lean` reads one question a line and answers with what the definitions above say. `StudyModelTest.kt` asks. -/

/-- Numbers divided by commas, `-` for none. -/
def numbers (text : String) : Option (List (Option Nat)) :=
  if text.isEmpty then some [] else (text.splitOn ",").mapM fun s => if s == "-" then some none else s.toNat?.map some

def reply (line : String) : Option String := do
  match line.splitOn " " with
  | ["fade", n, length, last, scheduled, knew] =>
    let n := n.toNat?
    let (length, last, scheduled) := (← length.toNat?, ← last.toNat?, ← scheduled.toNat?)
    let knew := knew.toList.map (· == '1')
    let l := n.map (level · knew)
    let hides := (n.map (hidden · (l.getD 0) length)).getD 0
    let isLearned := n.any fun n => l == some (n + 1)
    return s!"{hides} {isLearned} {due n knew last scheduled}"
  | ["today", perDay, introduced, day, days] =>
    let days ← numbers days
    let cards := today (← perDay.toNat?) (← introduced.toNat?) (← day.toNat?) (fun c => (days[c]?).join) (List.range days.length)
    return ",".intercalate (cards.map toString)
  | ["queue", count, knew] => return ",".intercalate ((answers (List.range (← count.toNat?)) (knew.toList.map (· == '1'))).map toString)
  | _ => none

partial def main : IO Unit := do
  let input ← IO.getStdin
  let output ← IO.getStdout
  output.putStrLn "ready"
  output.flush
  let rec loop : IO Unit := do
    let line ← input.getLine
    if line.isEmpty then return
    output.putStrLn ((reply (line.dropEndWhile (· == '\n')).toString).getD "cannot read this")
    output.flush
    loop
  loop
