# PHP Models — Condition Matching

## Problem

Input: a [Condition](glossary/glossary-models.md#condition), supplied scalar arguments or per-position alternatives, optional declared scalar defaults, and optional known prefixes of the unknown alternatives.
Output: holds, fails or undecidable under [the condition model](model-conditions.md).
Equality is equality of the corresponding commons-value Primitive Value, without numeric coercion. A [Caseless prefix](glossary/glossary-models.md#caseless-prefix) compares the folded string start, where folding maps only `A`-`Z` to `a`-`z`.

## Steps

1. For scalar-list matching, fail when the supplied list is shorter than the entire Condition.
2. Enumerate constrained positions; ignore wildcard positions.
3. For one known argument, an expected scalar holds exactly when the argument equals it. A Caseless prefix holds exactly when the argument is a string whose folded text starts with the folded prefix. A [Bit mask](glossary/glossary-models.md#bit-mask) holds exactly when the argument is an integer whose bitwise AND with the mask equals the mask.
4. For a scalar-list position, an unknown argument is undecidable; a known argument decides by step 3.
5. In alternatives matching only, for an omitted constrained position, mark the position by step 3 over its scalar default, and as failing if the default is absent.
6. For a supplied set, look up the known prefixes at that position and read each member. Only a Caseless prefix can use those prefixes. A known member decides by step 3. An unknown member at a Caseless prefix position with known prefixes is read once per known prefix: a known prefix at least as long as the Caseless prefix decides by step 3, a shorter one that starts the folded Caseless prefix is undecidable, and any other one fails. Any other unknown member is undecidable. Mark the position undecidable if the set is empty or a reading is undecidable; otherwise as holding if all readings hold, failing if all fail and undecidable if they differ.
7. Combine all constrained positions. Return failure if any position fails, undecidable if none fails and any is undecidable, and success if all hold.

## Invariants

- Each constrained position contributes one outcome.
- Positions are independent; the algorithm forms no Cartesian product.
- An unknown supplied argument is not an omitted argument.
- The declared null scalar is known and differs from the absence of a default.

## Termination

Every scan visits a finite pattern or finite supplied set; the number of unvisited constrained positions and alternatives decreases at each iteration.

## Complexity

Let p count pattern positions, c constrained positions and a the total number of supplied alternatives at constrained positions.
At a Caseless prefix position, each unknown alternative reads the entire set of known prefixes. Let q count those reads of individual prefixes, including repeated reads, and m the maximum number of prefixes read for one alternative, or zero if none are read.
Each Bit mask test takes constant time and space for one 64-bit AND and comparison. With constant-time indexed reads and expected constant-time map lookups, scalar matching takes O(p) time and O(c) temporary space. Alternatives matching takes O(p + a + q) time and O(c + m) temporary space. These bounds exclude the cost of reading and comparing string contents.

## Examples

The complete PHP default-binding example and its output are in [the model](model-conditions.md).
For expected `[true, false]`, an unknown first argument and a known true second argument produce fails; the second position decides even when the first is undecidable.
Expected `[true, _]` over one supplied true scalar fails the scalar-list length precondition, but alternatives matching holds because it never reads the trailing wildcard.
For `[{caselessPrefix: 'Location:'}]`, the alternatives `{"location: /a"}` hold, `{"X-To: /a"}` fail and `{unknown}` are undecidable; with the known prefix `Location: ` the unknown member holds, with `Loc` it stays undecidable, and with `X-` it fails.
For `[_, {bitsSet: 15}]`, the alternatives `{15}` and `{143}` hold, `{1}` and `{"15"}` fail, and `{15, 1}` and `{unknown}` are undecidable. An omitted second argument fails both with the declared default `0` and without a declared default.
