/-!
A model of how progress would sync between devices, made before the code. `README.md` says it in words.

Part 1: what a device works out from what it knows. Part 2: how devices come to know the same.
Part 3: simpler rules that look fine and lose something.
-/

/-! ## Lists in one order

What a device knows arrives in any order and more than once, so it is a list here, and not a set.
That the order does not matter then has to be proven. -/

class Total (α : Type) where
  lt : α → α → Bool
  irrefl : ∀ a, lt a a = false
  trans : ∀ {a b c}, lt a b = true → lt b c = true → lt a c = true
  tri : ∀ a b, lt a b = true ∨ a = b ∨ lt b a = true

open Total

instance : Total Nat where
  lt a b := decide (a < b)
  irrefl := by simp
  trans := by simp only [decide_eq_true_eq]; omega
  tri := by simp only [decide_eq_true_eq]; omega

instance : Total Bool where
  lt a b := !a && b
  irrefl := by decide
  trans := by intro a b c; revert a b c; decide
  tri := by decide

/-- The first differing part decides. -/
instance {α β} [Total α] [Total β] : Total (α × β) where
  lt a b := lt a.1 b.1 || (!lt b.1 a.1 && lt a.2 b.2)
  irrefl a := by simp [irrefl]
  trans {a b c} h k := by
    simp only [Bool.or_eq_true, Bool.and_eq_true, Bool.not_eq_true'] at *
    rcases tri a.1 b.1 with x | x | x <;> rcases tri b.1 c.1 with y | y | y
    · exact .inl (trans x y)
    · exact .inl (y ▸ x)
    · rcases k with k | k
      · exact .inl (trans x k)
      · simp [y] at k
    · exact .inl (x ▸ y)
    · rw [x, y] at h; rw [y] at k; rw [x, y]
      simp only [irrefl] at h k ⊢
      simp only [Bool.false_eq_true, false_or, true_and] at h k ⊢
      exact trans h k
    · rcases k with k | k
      · exact .inl (x ▸ k)
      · simp [y] at k
    all_goals
      rcases h with h | h
      · have := trans h x; simp [irrefl] at this
      · simp [x] at h
  tri a b := by
    simp only [Bool.or_eq_true, Bool.and_eq_true, Bool.not_eq_true']
    rcases tri a.1 b.1 with x | x | x
    · exact .inl (.inl x)
    · rw [x]; simp only [irrefl]
      rcases tri a.2 b.2 with y | y | y
      · exact .inl (.inr (by simp [y]))
      · exact .inr (.inl (Prod.ext x y))
      · exact .inr (.inr (.inr (by simp [y])))
    · exact .inr (.inr (.inl x))

/-- Anything that can be written as something with an order. -/
@[instance_reducible] def Total.by {α β} [Total β] (f : α → β) (inj : ∀ {a b}, f a = f b → a = b) : Total α where
  lt a b := lt (f a) (f b)
  irrefl a := irrefl (f a)
  trans := trans
  tri a b := by rcases tri (f a) (f b) with h | h | h <;> simp [h]; exact .inr (.inl (inj h))

def listLt {α} [Total α] : List α → List α → Bool
  | _, [] => false
  | [], _ :: _ => true
  | a :: l, b :: m => lt a b || (!lt b a && listLt l m)

/-- A list is nothing, or its first and the rest, which is a pair. -/
instance {α} [Total α] : Total (List α) where
  lt := listLt
  irrefl l := by induction l <;> simp_all [listLt, irrefl]
  trans {a b c} := by
    induction a generalizing b c with
    | nil => cases b <;> cases c <;> simp [listLt]
    | cons x a ih =>
      cases b with
      | nil => simp [listLt]
      | cons y b =>
        cases c with
        | nil => simp [listLt]
        | cons z c =>
          simp only [listLt, Bool.or_eq_true, Bool.and_eq_true, Bool.not_eq_true']
          intro h k
          rcases tri x y with p | p | p <;> rcases tri y z with q | q | q
          · exact .inl (trans p q)
          · exact .inl (q ▸ p)
          · rcases k with k | k
            · exact .inl (trans p k)
            · simp [q] at k
          · exact .inl (p ▸ q)
          · subst p; subst q
            simp only [irrefl, Bool.false_eq_true, false_or, true_and] at h k ⊢
            exact ih h k
          · rcases k with k | k
            · exact .inl (p ▸ k)
            · simp [q] at k
          all_goals
            rcases h with h | h
            · have := trans h p; simp [irrefl] at this
            · simp [p] at h
  tri a := by
    induction a with
    | nil => intro b; cases b <;> simp [listLt]
    | cons x a ih =>
      intro b
      cases b with
      | nil => simp [listLt]
      | cons y b =>
        simp only [listLt, Bool.or_eq_true, Bool.and_eq_true, Bool.not_eq_true']
        rcases tri x y with p | p | p
        · exact .inl (.inl p)
        · subst p; simp only [irrefl]
          rcases ih b with q | q | q <;> simp [q]
        · exact .inr (.inr (.inl p))

section Canon
variable {α : Type} [Total α]

def ins (a : α) : List α → List α
  | [] => [a]
  | b :: l => if lt a b then a :: b :: l else if lt b a then b :: ins a l else b :: l

/-- Sorted and without duplicates. -/
def canon (l : List α) : List α := l.foldr ins []

abbrev Sorted (l : List α) := l.Pairwise (lt · · = true)

theorem mem_ins {x a : α} {l : List α} : x ∈ ins a l ↔ x = a ∨ x ∈ l := by
  induction l with
  | nil => simp [ins]
  | cons b l ih =>
    simp only [ins]
    split
    · simp
    · split
      · simp only [List.mem_cons, ih]; grind
      · next h k => rcases tri a b with e | e | e <;> simp_all

theorem mem_canon {x : α} {l : List α} : x ∈ canon l ↔ x ∈ l := by
  induction l with
  | nil => simp [canon]
  | cons a l ih => simp only [canon, List.foldr_cons, mem_ins, List.mem_cons] at *; rw [ih]

theorem sorted_ins {a : α} {l : List α} (h : Sorted l) : Sorted (ins a l) := by
  induction l with
  | nil => simp [ins]
  | cons b l ih =>
    have ⟨hb, hl⟩ := List.pairwise_cons.1 h
    simp only [ins]
    split
    · next k =>
      refine List.pairwise_cons.2 ⟨fun x hx => ?_, h⟩
      rcases List.mem_cons.1 hx with e | e
      · exact e ▸ k
      · exact trans k (hb x e)
    · split
      · next k =>
        refine List.pairwise_cons.2 ⟨fun x hx => ?_, ih hl⟩
        rcases mem_ins.1 hx with e | e
        · exact e ▸ k
        · exact hb x e
      · exact h

theorem sorted_canon (l : List α) : Sorted (canon l) := by
  induction l with
  | nil => exact .nil
  | cons a l ih => exact sorted_ins ih

theorem sorted_ext {l m : List α} (hl : Sorted l) (hm : Sorted m) (h : ∀ x, x ∈ l ↔ x ∈ m) : l = m := by
  induction l generalizing m with
  | nil => cases m with
    | nil => rfl
    | cons b m => have := (h b).2 (by simp); simp at this
  | cons a l ih => cases m with
    | nil => have := (h a).1 (by simp); simp at this
    | cons b m =>
      have ⟨ha, hl⟩ := List.pairwise_cons.1 hl
      have ⟨hb, hn⟩ := List.pairwise_cons.1 hm
      have e : a = b := by
        rcases List.mem_cons.1 ((h a).1 (by simp)) with e | e
        · exact e
        · rcases List.mem_cons.1 ((h b).2 (by simp)) with k | k
          · exact k.symm
          · have := trans (hb a e) (ha b k); simp [irrefl] at this
      subst e
      congr 1
      refine ih hl hn fun x => ?_
      constructor
      · intro hx
        rcases List.mem_cons.1 ((h x).1 (by simp [hx])) with e | e
        · have := ha x hx; simp [e, irrefl] at this
        · exact e
      · intro hx
        rcases List.mem_cons.1 ((h x).2 (by simp [hx])) with e | e
        · have := hb x hx; simp [e, irrefl] at this
        · exact e

theorem canon_congr {l m : List α} (h : ∀ x, x ∈ l ↔ x ∈ m) : canon l = canon m :=
  sorted_ext (sorted_canon l) (sorted_canon m) (by simpa [mem_canon] using h)

/-- The last in order. -/
def top (l : List α) : Option α := (canon l).getLast?

theorem top_congr {l m : List α} (h : ∀ x, x ∈ l ↔ x ∈ m) : top l = top m := by rw [top, top, canon_congr h]

theorem top_mem {l : List α} {a : α} (h : top l = some a) : a ∈ l := mem_canon.1 (List.mem_of_getLast? h)

theorem top_of_max {l : List α} {a : α} (ha : a ∈ l) (h : ∀ b ∈ l, b = a ∨ lt b a = true) : top l = some a := by
  have hs := sorted_canon l
  have ha := mem_canon.2 ha
  have h : ∀ b ∈ canon l, b = a ∨ lt b a = true := fun b hb => h b (mem_canon.1 hb)
  unfold top
  generalize canon l = m at *
  obtain ⟨xs, ys, rfl⟩ := List.append_of_mem ha
  cases ys with
  | nil => simp
  | cons y ys =>
    have k : lt a y = true := (List.pairwise_cons.1 (List.pairwise_append.1 hs).2.1).1 y (by simp)
    rcases h y (by simp) with e | e
    · simp [e, irrefl] at k
    · have := trans k e; simp [irrefl] at this

/-- **Keeping only the last of each list is enough**: merging those gives the last of both. -/
theorem latest_is_enough (l m : List α) : top (l ++ m) = top ((top l).toList ++ (top m).toList) := by
  have last {k : List α} {a} (h : top k = some a) : ∀ b ∈ k, b = a ∨ lt b a = true := fun b hb => by
    have hs := sorted_canon k
    obtain ⟨xs, e⟩ := List.getLast?_eq_some_iff.1 h
    have hb := mem_canon.2 hb
    rw [e] at hs hb
    rcases List.mem_append.1 hb with x | x
    · exact .inr ((List.pairwise_append.1 hs).2.2 b x a (by simp))
    · exact .inl (by simpa using x)
  have none {k : List α} (h : top k = none) : k = [] := by
    have e : canon k = [] := List.getLast?_eq_none_iff.1 h
    exact List.eq_nil_iff_forall_not_mem.2 fun x hx => by have := mem_canon.2 hx; simp [e] at this
  have one (a : α) : top [a] = some a := rfl
  cases hl : top l with
  | none => cases hm : top m with
    | none => simp [none hl, none hm, top, canon]
    | some b => simp [none hl, hm, one]
  | some a => cases hm : top m with
    | none => simp [none hm, hl, one]
    | some b =>
      have ha := top_mem hl; have hb := top_mem hm
      have most {c : α} (hc : c = a ∨ c = b) (h : a = c ∨ lt a c = true) (h' : b = c ∨ lt b c = true) :
          top (l ++ m) = top ((some a).toList ++ (some b).toList) := by
        have up {x y : α} (e : x = y ∨ lt x y = true) (e' : y = c ∨ lt y c = true) : x = c ∨ lt x c = true := by
          rcases e with rfl | e
          · exact e'
          · rcases e' with rfl | e'
            · exact .inr e
            · exact .inr (trans e e')
        rw [top_of_max (a := c) (l := l ++ m), top_of_max (a := c) (l := (some a).toList ++ (some b).toList)]
        · rcases hc with rfl | rfl <;> simp
        · intro x hx
          have hx : x = a ∨ x = b := by simpa using hx
          rcases hx with rfl | rfl <;> assumption
        · rcases hc with rfl | rfl <;> simp [ha, hb]
        · intro x hx
          exact (List.mem_append.1 hx).elim (fun x' => up (last hl x x') h) (fun x' => up (last hm x x') h')
      rcases tri a b with t | t | t
      · exact most (.inr rfl) (.inr t) (.inl rfl)
      · exact most (.inl rfl) (.inl rfl) (.inl t.symm)
      · exact most (.inl rfl) (.inl rfl) (.inr t)
end Canon

/-! ## Part 1: what a device works out

All that is kept is a log of events, which never change. The schedule and the cards are worked out from it. -/

/-- An answer. `slot` is a card in one direction, `rest` whatever else is stored about it. -/
structure Answer where
  at_ : Nat
  slot : Nat
  day : Nat
  knew : Bool
  rest : Nat
deriving DecidableEq, Repr

/-- FSRS's memory of a card. The numbers in it do not matter here. -/
abbrev Memory := Nat

/-- The schedule of a card from before answers were logged, and the times of the logged ones that are in it already. -/
structure Base where
  slot : Nat
  lastDay : Nat
  memory : Memory
  covers : List Nat
deriving DecidableEq, Repr

/-- A card of your own as it was saved. No text: deleted. A card removed from the deck works the same. -/
structure Version where
  card : Nat
  stamp : Nat
  text : Option Nat
deriving DecidableEq, Repr

inductive Event where
  | answer (a : Answer)
  | undo (at_ slot : Nat)
  | base (b : Base)
  | version (v : Version)
deriving DecidableEq, Repr

abbrev Log := List Event

/-- By time first. The rest only decides ties, but the same way everywhere. -/
instance : Total Answer := Total.by (fun a => (a.at_, a.slot, a.day, a.knew, a.rest)) (by intro a b; cases a; cases b; simp)
instance : Total Base := Total.by (fun b => (b.lastDay, b.slot, b.memory, b.covers)) (by intro a b; cases a; cases b; simp; grind)
instance : Total Version := Total.by (fun v => (v.stamp, v.card, v.text.toList)) (by
  intro a b; cases a with | mk _ _ s => cases b with | mk _ _ t => cases s <;> cases t <;> simp <;> grind)

def Log.answers (s : Log) (slot : Nat) : List Answer := s.filterMap fun | .answer a => if a.slot = slot then some a else none | _ => none
def Log.bases (s : Log) (slot : Nat) : List Base := s.filterMap fun | .base b => if b.slot = slot then some b else none | _ => none
def Log.versions (s : Log) (card : Nat) : List Version := s.filterMap fun | .version v => if v.card = card then some v else none | _ => none

theorem mem_answers {s : Log} {k a} : a ∈ s.answers k ↔ .answer a ∈ s ∧ a.slot = k := by
  simp only [Log.answers, List.mem_filterMap]
  constructor
  · rintro ⟨e, h, g⟩; cases e <;> grind
  · rintro ⟨h, g⟩; exact ⟨_, h, by simp [g]⟩

theorem mem_bases {s : Log} {k b} : b ∈ s.bases k ↔ .base b ∈ s ∧ b.slot = k := by
  simp only [Log.bases, List.mem_filterMap]
  constructor
  · rintro ⟨e, h, g⟩; cases e <;> grind
  · rintro ⟨h, g⟩; exact ⟨_, h, by simp [g]⟩

theorem mem_versions {s : Log} {k v} : v ∈ s.versions k ↔ .version v ∈ s ∧ v.card = k := by
  simp only [Log.versions, List.mem_filterMap]
  constructor
  · rintro ⟨e, h, g⟩; cases e <;> grind
  · rintro ⟨h, g⟩; exact ⟨_, h, by simp [g]⟩

def Log.base? (s : Log) (slot : Nat) : Option Base := top (s.bases slot)

def Log.counts (s : Log) (a : Answer) : Bool :=
  decide (.undo a.at_ a.slot ∉ s) && ((s.base? a.slot).all fun b => decide (a.at_ ∉ b.covers))

/-- The answers to replay, in order. -/
def Log.replayed (s : Log) (slot : Nat) : List Answer := canon ((s.answers slot).filter s.counts)

/-- `step` is FSRS. Nothing here depends on how it works. -/
def Log.schedule (step : Option Memory → Answer → Memory) (s : Log) (slot : Nat) : Option Memory :=
  (s.replayed slot).foldl (fun m a => some (step m a)) ((s.base? slot).map (·.memory))

/-- A card of your own, if there is one. -/
def Log.card (s : Log) (card : Nat) : Option Nat := (top (s.versions card)).bind (·.text)

/-- The same events, in whatever order and however often. -/
def Same (s t : Log) := ∀ e, e ∈ s ↔ e ∈ t

/-- What a person sees is the same. -/
def Agree (s t : Log) := (∀ step slot, s.schedule step slot = t.schedule step slot) ∧ ∀ c, s.card c = t.card c

/-- **Devices that know the same show the same**, whatever way they got to know it. -/
theorem agree {s t : Log} (h : Same s t) : Agree s t := by
  have hb k : s.base? k = t.base? k := top_congr fun b => by simp only [mem_bases, h _]
  have hc a : s.counts a = t.counts a := by simp only [Log.counts, hb, h _]
  have hr k : s.replayed k = t.replayed k := canon_congr fun a => by simp only [List.mem_filter, mem_answers, h _, hc]
  exact ⟨fun f k => by simp only [Log.schedule, hr, hb], fun c => by
    have : top (s.versions c) = top (t.versions c) := top_congr fun v => by simp only [mem_versions, h _]
    simp only [Log.card, this]⟩

/-- Merging is putting one log after the other. The next three: in any order, in any grouping, and as often as you like. -/
def merge (s t : Log) : Log := s ++ t

theorem merge_comm (s t) : Agree (merge s t) (merge t s) := agree fun e => by simp [merge, or_comm]
theorem merge_assoc (s t u) : Agree (merge (merge s t) u) (merge s (merge t u)) := agree fun e => by simp [merge]
theorem merge_twice (s t) : Agree (merge (merge s t) t) (merge s t) := agree fun e => by simp [merge]

/-- **No answer is forgotten**: it is replayed, or taken back, or in the schedule that the replay starts from. -/
theorem every_answer_counts {s : Log} {a : Answer} (h : .answer a ∈ s) :
    a ∈ s.replayed a.slot ∨ .undo a.at_ a.slot ∈ s ∨ ∃ b, s.base? a.slot = some b ∧ a.at_ ∈ b.covers := by
  by_cases hu : .undo a.at_ a.slot ∈ s
  · exact .inr (.inl hu)
  · cases hb : s.base? a.slot with
    | none => exact .inl (mem_canon.2 (by simp [mem_answers, h, Log.counts, hu, hb]))
    | some b =>
      by_cases hc : a.at_ ∈ b.covers
      · exact .inr (.inr ⟨b, rfl, hc⟩)
      · exact .inl (mem_canon.2 (by simp [mem_answers, h, Log.counts, hu, hb, hc]))

/-- **None is made up, counted twice, or replayed after it was taken back.** -/
theorem replayed_is_real {s : Log} {a : Answer} {k} (h : a ∈ s.replayed k) :
    .answer a ∈ s ∧ .undo a.at_ a.slot ∉ s ∧ ∀ b, s.base? a.slot = some b → a.at_ ∉ b.covers := by
  have h := mem_canon.1 h
  simp only [List.mem_filter, mem_answers, Log.counts, Bool.and_eq_true, decide_eq_true_eq] at h
  exact ⟨h.1.1, h.2.1, fun b hb => by simpa [hb] using h.2.2⟩

theorem replayed_once (s : Log) (k) : (s.replayed k).Nodup :=
  (sorted_canon _).imp fun h e => by simp [e, irrefl] at h

theorem replayed_in_order (s : Log) (k) : (s.replayed k).Pairwise (·.at_ ≤ ·.at_) :=
  (sorted_canon _).imp fun {a b} h => by
    change lt (a.at_, a.slot, a.day, a.knew, a.rest) (b.at_, b.slot, b.day, b.knew, b.rest) = true at h
    simp only [lt] at h
    grind

/-- **Taken back stays taken back**, whatever is merged later. -/
theorem undo_stays {s : Log} (t : Log) {a : Answer} {k} (h : .undo a.at_ a.slot ∈ s) : a ∉ (merge s t).replayed k :=
  fun r => (replayed_is_real r).2.1 (by simp [merge, h])

/-- The time to save a version with: the clock's, but always after every version this device knows. -/
def Log.stamp (s : Log) (now card : Nat) : Nat := (s.versions card).foldr (fun v m => max m (v.stamp + 1)) now

theorem stamp_after {s : Log} {now c v} (h : v ∈ s.versions c) : v.stamp < s.stamp now c := by
  unfold Log.stamp
  generalize s.versions c = l at h
  induction l with
  | nil => simp at h
  | cons w l ih =>
    simp only [List.foldr_cons]
    rcases List.mem_cons.1 h with e | e
    · subst e; omega
    · have := ih e; omega

/-- What was saved last wins over everything older, wherever that comes from. -/
theorem newest_wins {s : Log} {v : Version} (h : .version v ∈ s) (old : ∀ w ∈ s.versions v.card, w = v ∨ w.stamp < v.stamp) : s.card v.card = v.text := by
  have : top (s.versions v.card) = some v := top_of_max (mem_versions.2 ⟨h, rfl⟩) fun w hw => by
    rcases old w hw with e | e
    · exact .inl e
    · refine .inr ?_
      change lt (w.stamp, w.card, w.text.toList) (v.stamp, v.card, v.text.toList) = true
      simp [lt, e]
  simp [Log.card, this]

/-- **An edit or a deletion always takes effect**, however wrong the clocks are, also merged with a log that has nothing newer. -/
theorem edit_wins {s : Log} (now c : Nat) (text : Option Nat) (t : Log) (old : ∀ w ∈ t.versions c, w.stamp < s.stamp now c) :
    (merge (.version ⟨c, s.stamp now c, text⟩ :: s) t).card c = text := by
  refine newest_wins (v := ⟨c, s.stamp now c, text⟩) (by simp [merge]) fun w hw => ?_
  have ⟨h, e⟩ := mem_versions.1 hw
  simp only [merge, List.cons_append, List.mem_cons, List.mem_append] at h
  rcases h with h | h | h
  · exact .inl (by cases h; rfl)
  · exact .inr (stamp_after (mem_versions.2 ⟨h, e⟩))
  · exact .inr (old w (mem_versions.2 ⟨h, e⟩))

/-! ## Part 2: how devices come to know the same

Every device writes only files of its own, one a month, and reads all of them. -/

section Protocol
variable {Dev : Type} [DecidableEq Dev]

structure World (Dev : Type) where
  /-- What a device made, or was given as a backup file: what it puts in its own files. -/
  own : Dev → Log
  /-- What it read in the files of others. -/
  seen : Dev → Log
  /-- Broken, stolen or wiped. A new or reinstalled app is another device, which knows nothing. -/
  lost : Dev → Bool
  /-- Of a device and a month. -/
  drive : Nat → Nat → Log
  /-- Everything that ever happened. -/
  made : Log

def World.start : World Dev := ⟨fun _ => [], fun _ => [], fun _ => false, fun _ _ => [], []⟩

def World.knows (w : World Dev) (d : Dev) : Log := w.own d ++ w.seen d
def World.stored (w : World Dev) (e : Event) := ∃ i m, e ∈ w.drive i m

def put {α β} [DecidableEq α] (f : α → β) (a : α) (b : β) : α → β := fun x => if x = a then b else f x

/-- `ident` names a device's files, `month` says which of them an event goes in. -/
inductive Sync (ident : Dev → Nat) (month : Event → Nat) : World Dev → World Dev → Prop
  /-- An answer, an undo or an edit, also without a connection. -/
  | make (w d e) : w.lost d = false → Sync ident month w { w with own := put w.own d (e :: w.own d), made := e :: w.made }
  /-- A backup file, however old. Also what a device saw that is in no file any more. -/
  | receive (w d) (s : Log) : w.lost d = false → (∀ e ∈ s, e ∈ w.made) → Sync ident month w { w with own := put w.own d (s ++ w.own d) }
  /-- Replaces some of its files, without looking at them. Not all, if it is interrupted. -/
  | upload (w d) (months : Nat → Bool) : w.lost d = false → Sync ident month w
      { w with drive := fun i m => if i = ident d ∧ months m = true then (w.own d).filter (month · = m) else w.drive i m }
  /-- Reads any part of what is there: a file may be missing, old or broken. -/
  | download (w d) (s : Log) : w.lost d = false → (∀ e ∈ s, w.stored e) → Sync ident month w { w with seen := put w.seen d (s ++ w.seen d) }
  | lose (w d) : Sync ident month w { w with lost := put w.lost d true }

/-- Also, somebody deletes the app's data in Drive, or changes to another account. -/
inductive Step (ident : Dev → Nat) (month : Event → Nat) : World Dev → World Dev → Prop
  | sync {w w'} : Sync ident month w w' → Step ident month w w'
  | wipe (w) : Step ident month w { w with drive := fun _ _ => [] }

inductive Steps (r : World Dev → World Dev → Prop) : World Dev → World Dev → Prop
  | refl (w) : Steps r w w
  | tail {u v w} : Steps r u v → r v w → Steps r u w

omit [DecidableEq Dev] in
theorem Steps.trans' {r : World Dev → World Dev → Prop} {u v w} (h : Steps r u v) (k : Steps r v w) : Steps r u w := by
  induction k with
  | refl => exact h
  | tail _ s ih => exact .tail ih s

variable {ident : Dev → Nat} {month : Event → Nat}

abbrev Reachable (ident : Dev → Nat) (month : Event → Nat) (w : World Dev) := Steps (Step ident month) World.start w

/-- No two devices share files. -/
def Unique (ident : Dev → Nat) := ∀ a b, ident a = ident b → a = b

structure Good (ident : Dev → Nat) (month : Event → Nat) (w : World Dev) : Prop where
  own_made : ∀ d, ∀ e ∈ w.own d, e ∈ w.made
  seen_made : ∀ d, ∀ e ∈ w.seen d, e ∈ w.made
  drive_made : ∀ e, w.stored e → e ∈ w.made
  /-- A device still has all that is in its files. -/
  drive_own : ∀ d, w.lost d = false → ∀ m, ∀ e ∈ w.drive (ident d) m, e ∈ w.own d ∧ month e = m

theorem good_step (u : Unique ident) {w w' : World Dev} (g : Good ident month w) (s : Step ident month w w') : Good ident month w' := by
  obtain ⟨g1, g2, g3, g4⟩ := g
  cases s with
  | wipe => exact ⟨g1, g2, by simp [World.stored], by simp⟩
  | sync s =>
    cases s with
    | make d e h =>
      refine ⟨fun x a ha => ?_, fun x a ha => by simp [g2 x a ha], fun a ha => by simp [g3 a ha], fun x hx m a ha => ?_⟩
      · simp only [put] at ha; split at ha <;> grind
      · have := g4 x hx m a ha; simp only [put]; split <;> grind
    | receive d s h hs =>
      refine ⟨fun x a ha => ?_, g2, g3, fun x hx m a ha => ?_⟩
      · simp only [put] at ha; split at ha <;> grind
      · have := g4 x hx m a ha; simp only [put]; split <;> grind
    | upload d months h =>
      refine ⟨g1, g2, fun a ha => ?_, fun x hx m a ha => ?_⟩
      · obtain ⟨i, m, ha⟩ := ha
        simp only at ha
        split at ha
        · exact g1 d a (List.mem_filter.1 ha).1
        · exact g3 a ⟨i, m, ha⟩
      · simp only at ha
        split at ha
        · next k => have := u _ _ k.1; subst this; simpa using ha
        · exact g4 x hx m a ha
    | download d s h hs =>
      refine ⟨g1, fun x a ha => ?_, g3, g4⟩
      simp only [put] at ha; split at ha <;> grind
    | lose d =>
      refine ⟨g1, g2, g3, fun x hx => g4 x ?_⟩
      simp only [put] at hx; split at hx <;> simp_all

theorem good_steps (u : Unique ident) {v w : World Dev} (g : Good ident month v) (r : Steps (Step ident month) v w) : Good ident month w := by
  induction r with
  | refl => exact g
  | tail _ s ih => exact good_step u ih s

theorem good (u : Unique ident) {w : World Dev} (r : Reachable ident month w) : Good ident month w :=
  good_steps u ⟨by simp [World.start], by simp [World.start], by simp [World.start, World.stored], by simp [World.start]⟩ r

/-- **No device ever forgets**, whatever the others or Drive do. -/
theorem device_keeps {w w' : World Dev} (s : Steps (Step ident month) w w') {d e} (h : e ∈ w.knows d) : e ∈ w'.knows d := by
  induction s with
  | refl => exact h
  | tail _ s ih =>
    cases s with
    | wipe => exact ih
    | sync s => cases s <;> simp only [World.knows, put] at * <;> grind

/-- **No device ever removes anything from Drive.** So what was uploaded once outlives the device. -/
theorem drive_keeps_one {w w' : World Dev} (g : Good ident month w) (s : Sync ident month w w') {i m e} (h : e ∈ w.drive i m) : e ∈ w'.drive i m := by
  cases s with
  | upload d months l =>
    simp only
    split
    · next k => have := g.drive_own d l m e (k.1 ▸ h); simp [this]
    · exact h
  | _ => exact h

theorem drive_keeps (u : Unique ident) {w w' : World Dev} (r : Reachable ident month w) (s : Steps (Sync ident month) w w') {i m e} (h : e ∈ w.drive i m) : e ∈ w'.drive i m := by
  have : Good ident month w' ∧ e ∈ w'.drive i m := by
    induction s with
    | refl => exact ⟨good u r, h⟩
    | tail _ s ih => exact ⟨good_step u ih.1 (.sync s), drive_keeps_one ih.1 s ih.2⟩
  exact this.2

/-- Everybody has uploaded what they know that is not there, and read what is. -/
def Settled (w : World Dev) := ∀ d, w.lost d = false → ∀ e, e ∈ w.knows d ↔ w.stored e

omit [DecidableEq Dev] in
/-- **Once synced, all devices show the same.** -/
theorem settled_agree {w : World Dev} (s : Settled w) {a b} (ha : w.lost a = false) (hb : w.lost b = false) : Agree (w.knows a) (w.knows b) :=
  agree fun e => (s a ha e).trans (s b hb e).symm

theorem upload_all (u : Unique ident) (ds : List Dev) {w : World Dev} (g : Good ident month w) :
    ∃ w', Steps (Sync ident month) w w' ∧ Good ident month w' ∧ w'.lost = w.lost ∧ (∀ d, ∀ e ∈ w.knows d, e ∈ w'.knows d) ∧
      (∀ e, w.stored e → w'.stored e) ∧ ∀ d ∈ ds, w.lost d = false → ∀ e ∈ w'.knows d, w'.stored e := by
  induction ds with
  | nil => exact ⟨w, .refl w, g, rfl, fun _ _ h => h, fun _ h => h, by simp⟩
  | cons d ds ih =>
    obtain ⟨v, sv, gv, lv, kv, tv, uv⟩ := ih
    by_cases hd : w.lost d = false
    · have s1 := Sync.receive (ident := ident) (month := month) v d (v.seen d) (by rw [lv, hd]) (gv.seen_made d)
      have g1 := good_step u gv (.sync s1)
      have s2 := Sync.upload (ident := ident) (month := month) { v with own := put v.own d (v.seen d ++ v.own d) } d (fun _ => true) (show v.lost d = false by rw [lv, hd])
      have g2 := good_step u g1 (.sync s2)
      have keep : ∀ e, v.stored e → World.stored _ e := fun e ⟨i, m, h⟩ => ⟨i, m, drive_keeps_one g1 s2 (drive_keeps_one gv s1 h)⟩
      refine ⟨_, .tail (.tail sv s1) s2, g2, lv, fun x e h => ?_, fun e h => keep e (tv e h), fun x hx l e h => ?_⟩
      · have := kv x e h; simp only [World.knows, put] at *; split <;> grind
      · by_cases hxd : x = d
        · subst hxd
          refine ⟨ident x, month e, ?_⟩
          simp only [World.knows, put] at h ⊢
          simp at h ⊢
          grind
        · refine keep e (uv x (by simpa [hxd] using hx) l e ?_)
          simpa [World.knows, put, hxd] using h
    · exact ⟨v, sv, gv, lv, kv, tv, fun x hx l => uv x ((List.mem_cons.1 hx).resolve_left fun e => hd (e ▸ l)) l⟩

theorem download_all (ds : List Dev) {w : World Dev} (g : Good ident month w) :
    ∃ w', Steps (Sync ident month) w w' ∧ w'.lost = w.lost ∧ w'.own = w.own ∧ w'.drive = w.drive ∧
      (∀ d, ∀ e ∈ w.seen d, e ∈ w'.seen d) ∧ (∀ d, ∀ e ∈ w'.seen d, e ∈ w.seen d ∨ w.stored e) ∧
      ∀ d ∈ ds, w.lost d = false → ∀ e, w.stored e → e ∈ w'.seen d := by
  classical
  induction ds with
  | nil => exact ⟨w, .refl w, rfl, rfl, rfl, fun _ _ h => h, fun _ _ h => .inl h, by simp⟩
  | cons d ds ih =>
    obtain ⟨v, sv, lv, ov, dv, kv, bv, uv⟩ := ih
    by_cases hd : w.lost d = false
    · have st e : v.stored e ↔ w.stored e := by simp [World.stored, dv]
      have s1 := Sync.download (ident := ident) (month := month) v d (w.made.filter fun e => decide (w.stored e)) (by rw [lv, hd]) (by simp [st])
      refine ⟨_, .tail sv s1, lv, ov, dv, fun x e h => ?_, fun x e h => ?_, fun x hx l e h => ?_⟩
      · have := kv x e h; simp only [put]; split <;> grind
      · simp only [put] at h
        split at h
        · rcases List.mem_append.1 h with h | h
          · exact .inr (by simpa using (List.mem_filter.1 h).2)
          · exact bv x e (by simp_all)
        · exact bv x e h
      · simp only [put]
        split
        · exact List.mem_append.2 (.inl (by simp [h, g.drive_made e h]))
        · next k => exact uv x (by simpa [k] using hx) l e h
    · exact ⟨v, sv, lv, ov, dv, kv, bv, fun x hx l => uv x ((List.mem_cons.1 hx).resolve_left fun e => hd (e ▸ l)) l⟩

/-- **From any mess, one round of syncing settles everything**: each device uploads, then each downloads.
All that a working device knew, and all that was in Drive, is then on every one of them. -/
theorem can_settle (u : Unique ident) {w : World Dev} (r : Reachable ident month w) (ds : List Dev) (all : ∀ d, d ∈ ds) :
    ∃ w', Steps (Sync ident month) w w' ∧ w'.lost = w.lost ∧ Settled w' ∧
      ∀ e, (w.stored e ∨ ∃ d, w.lost d = false ∧ e ∈ w.knows d) → ∀ d, w'.lost d = false → e ∈ w'.knows d := by
  obtain ⟨v, sv, gv, lv, kv, tv, uv⟩ := upload_all u ds (good u r)
  obtain ⟨x, sx, lx, ox, dx, kx, bx, ux⟩ := download_all ds gv
  have st e : x.stored e ↔ v.stored e := by simp [World.stored, dx]
  have settled : Settled x := fun d hd e => by
    have hd : w.lost d = false := by rw [← lv, ← lx, hd]
    rw [st]
    constructor
    · intro h
      simp only [World.knows, ox, List.mem_append] at h
      rcases h with h | h
      · exact uv d (all d) hd e (by simp [World.knows, h])
      · rcases bx d e h with h | h
        · exact uv d (all d) hd e (by simp [World.knows, h])
        · exact h
    · intro h; simp [World.knows, ux d (all d) (by rw [lv, hd]) e h]
  refine ⟨x, sv.trans' sx, lx.trans lv, settled, fun e h d hd => (settled d hd e).2 ((st e).2 ?_)⟩
  rcases h with h | ⟨a, ha, h⟩
  · exact tv e h
  · exact uv a (all a) ha e (kv a e h)
end Protocol

/-! ## Part 3: what goes wrong with simpler rules

Each of these is an example of a loss, checked by running it. -/

namespace Traps
def a1 : Answer := ⟨1, 0, 1, true, 0⟩
def a2 : Answer := ⟨2, 0, 1, false, 0⟩
def a3 : Answer := ⟨3, 0, 1, true, 0⟩

/-- Syncing the schedule, and the latest review wins: the other device's answer is gone. -/
def latestReview (s t : Nat × List Nat) := if s.1 < t.1 then t else s
example : latestReview (2, [1, 2]) (3, [1, 3]) = (3, [1, 3]) := by decide

/-- Ordering by time only: at the same time, the order they arrived in decides, and devices differ. -/
def putByTime (a : Answer) : List Answer → List Answer
  | [] => [a]
  | b :: l => if a.at_ ≤ b.at_ then a :: b :: l else b :: putByTime a l
def byTime (l : List Answer) : List Answer := l.foldr putByTime []
def b2 : Answer := ⟨2, 0, 1, true, 5⟩
example : byTime [a2, b2] ≠ byTime [b2, a2] := by decide
example : canon [a2, b2] = canon [b2, a2] := by decide

/-- Replaying what came after the old schedule by time: an answer of the other device from before it (1) is in neither.
So the old schedule has to say which answers are in it. -/
def oldBase : Base := ⟨0, 1, 7, [2]⟩
def replayAfter (b : Base) (l : List Answer) := l.filter fun a => decide (b.covers.foldr max 0 < a.at_)
example : a1 ∉ replayAfter oldBase [a1, a2, a3] ∧ a1.at_ ∉ oldBase.covers := by decide
example : Log.replayed [.base oldBase, .answer a3, .answer a2, .answer a1] 0 = [a1, a3] := by decide

/-- "The latest wins, mine if at the same time": two devices swap versions and stay different. -/
def keepMine (mine theirs : Version) := if mine.stamp < theirs.stamp then theirs else mine
example : keepMine ⟨0, 5, some 1⟩ ⟨0, 5, some 2⟩ ≠ keepMine ⟨0, 5, some 2⟩ ⟨0, 5, some 1⟩ := by decide

/-- Saving with the clock's time: after an edit on a phone whose clock is ahead (100), one on another (50) does nothing. -/
def ahead : Log := [.version ⟨0, 100, some 1⟩]
example : Log.card (.version ⟨0, 50, some 2⟩ :: ahead) 0 = some 1 := by decide
example : Log.card (.version ⟨0, ahead.stamp 50 0, some 2⟩ :: ahead) 0 = some 2 := by decide

/-- Cards numbered 1, 2, 3 on every device: two different first cards become one. -/
example : ∀ c, Log.card [.version ⟨1, 5, some 10⟩, .version ⟨1, 6, some 20⟩] c ≠ some 10 := by
  intro c; by_cases h : c = 1
  · subst h; decide
  · simp [Log.card, Log.versions, Ne.symm h, top, canon]

/-- Two phones that share a name for their files, one being a copy of the other: the second upload replaces the first,
and if the first phone is then lost, so is its answer. -/
theorem shared_name_loses (month : Event → Nat) : ∃ w w' : World Bool, Reachable (fun _ => 0) month w ∧
    Steps (Sync (fun _ => 0) month) w w' ∧ w.stored (.answer a1) ∧ ¬ w'.stored (.answer a1) ∧ ∀ d, w'.lost d = false → .answer a1 ∉ w'.knows d := by
  refine ⟨_, _, .tail (.tail (.refl _) (.sync (.make _ true (.answer a1) rfl))) (.sync (.upload _ true (fun _ => true) rfl)),
    .tail (.tail (.refl _) (.upload _ false (fun _ => true) rfl)) (.lose _ true), ⟨0, month (.answer a1), by simp [put]⟩, ?_, ?_⟩
  · simp [World.stored, put, World.start]
  · intro d; cases d <;> simp [put, World.knows, World.start]

/-- Uploading only what a device made itself: phone `true` is gone, and Drive is emptied. Phone `false` saw its answer,
has nothing of its own to upload, and has uploaded everything, but no new phone will ever hear of it. -/
theorem emptied_drive_forgets (month : Event → Nat) : ∃ w : World Bool, Reachable (fun d => if d then 1 else 0) month w ∧
    .answer a1 ∈ w.knows false ∧ w.own false = [] ∧ ¬ w.stored (.answer a1) := by
  refine ⟨_, .tail (.tail (.tail (.tail (.tail (.refl _) (.sync (.make _ true (.answer a1) rfl))) (.sync (.upload _ true (fun _ => true) rfl)))
    (.sync (.download _ false [.answer a1] rfl ?_))) (.sync (.lose _ true))) (.wipe _), ?_, ?_, ?_⟩
  · intro e h; exact ⟨1, month e, by simp_all [put]⟩
  · simp [World.knows, put]
  · simp [put, World.start]
  · simp [World.stored]

/-- Uploading only this month's file: an answer in a backup file from an earlier month never gets there. -/
theorem old_month_stays_behind : ∃ w : World Unit, Reachable (fun _ => 0) (fun | .answer a => a.at_ | _ => 0) w ∧
    .answer a1 ∈ w.own () ∧ .answer a2 ∈ w.own () ∧ w.stored (.answer a2) ∧ ¬ w.stored (.answer a1) := by
  refine ⟨_, .tail (.tail (.tail (.refl _) (.sync (.make _ () (.answer a1) rfl))) (.sync (.make _ () (.answer a2) rfl)))
    (.sync (.upload _ () (· = 2) rfl)), ?_, ?_, ⟨0, 2, ?_⟩, ?_⟩
  · simp [put]
  · simp [put]
  · simp [put, a1, a2]
  · rintro ⟨i, m, h⟩; simp only at h; split at h <;> simp_all [put, a1, a2, World.start]

/-! What the rules above do not solve either. -/

/-- An answer that is in an old schedule cannot be taken back any more, as FSRS cannot be run backwards. -/
example : Log.replayed [.base oldBase, .answer a2, .undo 2 0] 0 = [] ∧ (Log.base? [.base oldBase, .answer a2, .undo 2 0] 0) = some oldBase := by decide

/-- With two old schedules of one card, one is used. The answers that were logged count, but what only the other one knew does not. -/
example : ∀ step, Log.schedule step [.base ⟨0, 1, 7, []⟩, .base ⟨0, 2, 9, []⟩] 0 = some 9 := by intro _; rfl

/-- Two people editing one card without having seen the other's edit: one edit is kept, the same one everywhere. -/
example : Log.card [.version ⟨0, 5, some 1⟩, .version ⟨0, 5, some 2⟩] 0 = Log.card [.version ⟨0, 5, some 2⟩, .version ⟨0, 5, some 1⟩] 0 := by decide

/-- Cards with the numbers 1, 2, 3 get an id made from the number and the text. If one was changed since, an old backup file brings the old text back as a card of its own. -/
example (id : Nat → Nat → Nat) (differ : ∀ {m s n t}, id m s = id n t → m = n ∧ s = t) : id 1 10 ≠ id 1 20 := fun h => by simpa using (differ h).2
end Traps

/-! No `sorry`, and nothing assumed but Lean's own axioms. -/
#print axioms agree
#print axioms every_answer_counts
#print axioms replayed_is_real
#print axioms undo_stays
#print axioms edit_wins
#print axioms device_keeps
#print axioms drive_keeps
#print axioms settled_agree
#print axioms can_settle
#print axioms latest_is_enough

/-! ## The model as a program

`lean --run Sync.lean` reads one log a line and answers with what the definitions above make of it. `ModelTest.kt` compares the app with that. -/

def Event.parse (text : String) : Option Event := do
  match text.splitOn " " with
  | "answer" :: l => match ← l.mapM (·.toNat?) with
    | [at_, slot, day, knew, rest] => some (.answer ⟨at_, slot, day, knew = 1, rest⟩)
    | _ => none
  | "undo" :: l => match ← l.mapM (·.toNat?) with
    | [at_, slot] => some (.undo at_ slot)
    | _ => none
  | "base" :: l => match ← l.mapM (·.toNat?) with
    | slot :: lastDay :: memory :: covers => some (.base ⟨slot, lastDay, memory, covers⟩)
    | _ => none
  | "version" :: l => match ← l.mapM (·.toNat?) with
    | [card, stamp] => some (.version ⟨card, stamp, none⟩)
    | [card, stamp, text] => some (.version ⟨card, stamp, some text⟩)
    | _ => none
  | _ => none

/-- Each slot as its base and the answers to replay, then each card as its text. -/
def Log.show (s : Log) (slots cards : Nat) : String :=
  let or (o : Option Nat) := (o.map toString).getD "-"
  let slot k := " ".intercalate (or ((s.base? k).map (·.memory)) :: (s.replayed k).map fun a => s!"{a.at_},{a.day},{a.knew},{a.rest}")
  ";".intercalate ((List.range slots).map slot ++ (List.range cards).map fun c => or (s.card c))

partial def main : IO Unit := do
  let input ← IO.getStdin
  let output ← IO.getStdout
  output.putStrLn "ready"
  output.flush
  let rec loop : IO Unit := do
    let line := (← input.getLine).trimAscii.toString
    if line.isEmpty then return
    let answer := match line.splitOn ";" with
      | slots :: cards :: events => do some (Log.show (← events.mapM Event.parse) (← slots.toNat?) (← cards.toNat?))
      | _ => none
    output.putStrLn (answer.getD "cannot read this")
    output.flush
    loop
  loop
