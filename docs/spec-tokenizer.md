# Tokenizer transition table construction

## Problem

Given a validated [Tokenizer language](glossary/glossary-vocabulary.md#tokenizer-language) declaration, construct a table with one destination for every [Tokenizer state](glossary/glossary-vocabulary.md#tokenizer-state) and byte, following [Reading One Byte](model-tokenizer.md#reading-one-byte).

## Steps

1. Fold ASCII uppercase letters in each word to lowercase. For each word set, collect every distinct nonempty prefix and mark whether it is a whole folded word in that set.
2. Allocate one plain row per declared state. For each tracked state, add one row per distinct prefix in its word set.
3. For each row and byte from 0 through 255, inspect the declared state's rules in order. Stop at the first applicable rule under [Reading One Byte](model-tokenizer.md#reading-one-byte).
4. For each cell, select the destination from that rule or the model's fallback when no rule applies. Apply the model's spelling transition with the ASCII-folded byte and store the resulting state in the cell.

A tracked state with no remaining prefix stays in its plain row on a transition to itself. Reentry from a different state can start a prefix.

## Invariants

- Every row represents a plain state or a prefix of its own tracked word set.
- Each filled cell records the destination of the earliest applicable rule or the fallback when no rule applies.
- A prefix can be both a complete word and the beginning of a longer word.

## Termination

Each finite word contributes at most its length in prefixes. Each row has 256 cells, and each cell examines at most the finite rule list of its state.

## Complexity

Let P count rows, R be the largest rule count per state, N the total word length, W the largest word count in one set, and L the maximum length of a word or name, at least one. Assume constant-time byte membership and expected constant hash table probes, with up to O(L) time for string operations.

Prefix construction takes O(NWL) time because each prefix can be compared with every word in its set. The table takes O(256P(R + L)) expected time, including destination spelling and lookup. The table has 256P cells. Including prefix strings and destination names, construction uses O((N + 256P)L) space.
