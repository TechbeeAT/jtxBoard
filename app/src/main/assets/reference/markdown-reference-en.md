---
aliases:
  - Markdown help
tags:
  - jtx/help
---

# Markdown reference

jtx Board shows descriptions with **Markdown**, including the syntax of [Obsidian](https://obsidian.md/help/syntax). Each section first shows how to write something and then how it looks.

> [!tip] Try it out
> Copy an example into a note and see how it looks. On the first install, jtx also creates this reference as a note. The properties at the very top of the note (between the two `---`) are hidden.

## Contents

- [[#Headings]]
- [[#Paragraphs and line breaks]]
- [[#Text formatting]]
- [[#Links]]
- [[#Embeds]]
- [[#Lists]]
- [[#Tasks]]
- [[#Quotes]]
- [[#Callouts]]
- [[#Code]]
- [[#Tables]]
- [[#Horizontal rules]]
- [[#Footnotes]]
- [[#Comments]]
- [[#Escaping characters]]
- [[#Tags]]
- [[#Math]]
- [[#Diagrams]]
- [[#HTML]]
- [[#Embedding web pages]]

---

## Headings

```md
# Heading 1
## Heading 2
### Heading 3
```

# Heading 1
## Heading 2
### Heading 3
#### Heading 4
##### Heading 5
###### Heading 6

---

## Paragraphs and line breaks

An empty line starts a new paragraph. For a line break within a paragraph, end the line with two spaces (shown as `··` below) or with `<br>`.

```md
First line··
Second line

First line<br>Second line
```

First line  
Second line

First line<br>Second line

---

## Text formatting

```md
**bold**  *italic*  ***bold and italic***
~~strikethrough~~  ==highlight==  `code`
==🔴red== ==🟠orange== ==🟡yellow== ==🟢green== ==🔵blue== ==🟣purple==
```

- **bold** or __bold__
- *italic* or _italic_
- ***bold and italic***
- ~~strikethrough~~
- ==highlight==
- **bold with _italic_ part**
- `code`
- Colored highlights: ==🔴red== ==🟠orange== ==🟡yellow== ==🟢green== ==🔵blue== ==🟣purple==

---

## Links

### Links to notes

A link in double square brackets opens the entry with this title. A heading follows after `#`, a block after `#^` and your own text after `|`.

```md
[[Shopping list]]
[[Shopping list|my list]]
[[Recipes#Cake]]
[[#Text formatting]]
[[#^example-paragraph|to the paragraph]]
[[Manual.pdf]]
```

- To a heading of this note: [[#Text formatting]]
- To a subheading: [[#Links#External links]]
- To a paragraph with an identifier: [[#^example-paragraph|to the paragraph]]
- To a list with an identifier: [[#^example-list|to the list]]
- If there is no entry with this title, a message appears: [[This note does not exist]]

### External links

```md
[Obsidian help](https://obsidian.md/help/syntax)
https://obsidian.md
<info@example.com>
```

- [Obsidian help](https://obsidian.md/help/syntax)
- https://obsidian.md
- <info@example.com>

### Blocks with an identifier

An identifier like `^name` at the end of a paragraph makes it linkable. It is not shown.

```md
This paragraph can be linked. ^example-paragraph

- First item
- Second item

^example-list
```

This paragraph can be linked and embedded. ^example-paragraph

- First item of the list
- Second item of the list

^example-list

---

## Embeds

An `!` in front of a link shows the content right in the note: a whole note, a heading, a block or an attachment.

```md
![[Shopping list]]
![[Recipes#Cake]]
![[#^example-paragraph]]
![[Photo.jpg|200]]
![[Photo.jpg|100x150]]
![Description|120](Photo.jpg)
![[Manual.pdf]]
```

The paragraph from above, embedded:

![[#^example-paragraph]]

The list from above, embedded:

![[#^example-list]]

jtx looks for images and files among the attachments, first those of the entry itself, then those of all entries. The number after `|` is the width, `100x150` sets width and height.

---

## Lists

```md
- Item
* Item
+ Item

1. One
2. Two

1. First level
    - Second level
```

- With a minus
- Another item

1. One
2. Two
3. Three

1. First level
    - Second level
        1. Third level
    - Second level again
2. First level again

---

## Tasks

Tap a task to check or uncheck it. Open tasks come first, subtasks stay with their parent task.

```md
- [ ] Open
- [x] Done
    - [ ] Subtask
1. [ ] Numbered task
- [?] Question
- [/] In progress
- [-] Cancelled
- [!] Important
- [>] Deferred
```

- [ ] Open, tap to check
- [x] Done
- [ ] With **formatting** and a [[#Tasks|link]]
    - [x] Subtask done
    - [ ] Subtask open

1. [ ] Numbered task
2. [x] Numbered and done

Custom statuses:

- [?] Question
- [/] In progress
- [!] Important
- [-] Cancelled
- [>] Deferred

---

## Quotes

```md
> Quote
> > Quote within a quote
```

> You do not rise to the level of your goals. You fall to the level of your systems.
>
> — James Clear

> First level
> > Second level
> > > Third level

---

## Callouts

A callout is a quote that starts with `[!type]`. With `-` it is folded, with `+` it is unfolded but can be folded.

```md
> [!tip] Your own title
> Content with **formatting**.

> [!faq]- Folded
> Appears when tapped.
```

> [!note]
> `note`

> [!abstract]
> `abstract`, `summary`, `tldr`

> [!info]
> `info`

> [!todo]
> `todo`

> [!tip]
> `tip`, `hint`, `important`

> [!success]
> `success`, `check`, `done`

> [!question]
> `question`, `help`, `faq`

> [!warning]
> `warning`, `caution`, `attention`

> [!failure]
> `failure`, `fail`, `missing`

> [!danger]
> `danger`, `error`

> [!bug]
> `bug`

> [!example]
> `example`

> [!quote]
> `quote`, `cite`

> [!tip] Your own title
> A callout can contain **bold** text, ==highlights==, a list and code:
> - Item one
> - [ ] Task in a callout
>
> ```python
> print("Code in a callout")
> ```

> [!faq]- Folded (tap to open)
> Now I am visible.

> [!question] Can callouts be nested?
> > [!todo] Yes.
> > > [!example] Even several times.

---

## Code

Code within text goes between backticks, code blocks between three backticks. The language after the first three backticks selects the syntax highlighting.

````md
The word `print()` in the text.

```python
print("Hello")
```
````

The word `print()` in the text.

```python
def greeting(name):
    # comment
    return f"Hello {name}!"
```

```javascript
const sum = [1, 2, 3].reduce((a, b) => a + b, 0);
```

---

## Tables

```md
| First name | Last name |
| ---------- | --------- |
| Max        | Planck    |
| [[#Tables\|Link]] | **bold** |
```

| First name | Last name |
| ---------- | --------- |
| Max        | Planck    |
| Marie      | Curie     |
| [[#Tables\|Link]] | **bold** |

A vertical bar within a cell, e.g. in a link with your own text, is written as `\|`.

---

## Horizontal rules

```md
---
***
___
```

---

## Footnotes

```md
Text with a footnote.[^1] And one within the text.^[Inline footnote.]

[^1]: Text of the footnote.
```

Text with a footnote.[^1] One with a name.[^name] And one within the text.^[This is an inline footnote.]

[^1]: Text of the first footnote.
[^name]: Named footnotes are numbered as well.

The footnotes are listed at the end of the note. Tapping a number jumps there.

---

## Comments

Comments are only visible while editing.

```md
Visible %%hidden%% visible

%%
Whole block hidden
%%
```

Visible %%hidden%% visible

---

## Escaping characters

A `\` in front of a character writes it as it is.

```md
\*not italic\*
\# not a heading
1986\. A year, not a list.
```

\*not italic\*

\# not a heading

1986\. A year, not a list.

---

## Tags

A tag starts with `#`. Tapping it shows all entries with this category.

```md
#shopping #project/garden
```

- Simple: #example
- Nested: #project/garden
- Digits only are not a tag: #1984

---

## Math

Formulas are written in LaTeX: between single `$` within text, between double `$$` as a block of their own.

```md
Within a sentence: $e^{i\pi} + 1 = 0$

$$
\sum_{k=1}^{n} k = \frac{n(n+1)}{2}
$$
```

Within a sentence: $e^{i\pi} + 1 = 0$ and $a^2 + b^2 = c^2$. A price like 5 $ stays text.

$$
\sum_{k=1}^{n} k = \frac{n(n+1)}{2} \qquad \int_0^1 x^2 \, dx = \frac{1}{3}
$$

$$
\begin{vmatrix}a & b \\ c & d\end{vmatrix} = ad - bc
$$

---

## Diagrams

Diagrams are described with [Mermaid](https://mermaid.js.org). Tapping a node with the class `internal-link` opens the entry with this name.

````md
```mermaid
graph TD
    Start --> Question{Is it raining?}
    Question -->|Yes| Read
    Question -->|No| Garden
```
````

```mermaid
graph TD
    Start([Start]) --> Question{Is it raining?}
    Question -->|Yes| Read[Read a book]
    Question -->|No| Garden[Go to the garden]
```

```mermaid
sequenceDiagram
    Sensor->>Controller: It is too warm
    Controller->>Fan: Switch on
    Fan-->>Controller: Running
```

```mermaid
pie title Beds
    "Tomatoes" : 45
    "Lettuce" : 30
    "Herbs" : 25
```

---

## HTML

Some HTML elements work as well:

```html
<u>underlined</u> <mark>highlighted</mark> H<sub>2</sub>O 5<sup>2</sup>
<kbd>Ctrl</kbd> <span style="color: tomato">colored</span>
<details><summary>More</summary>Hidden</details>
```

<u>Underlined</u>, <s>strikethrough</s>, <mark>highlighted</mark>, <span style="color: tomato">colored</span>

Water is H<sub>2</sub>O, and 5<sup>2</sup> is 25. Save with <kbd>Ctrl</kbd> + <kbd>S</kbd>.

<details>
<summary>Show more</summary>
Hidden content.
</details>

---

## Embedding web pages

A YouTube video or a post on X appears as a preview that opens in the browser or the app when tapped. This needs an internet connection.

```md
![](https://www.youtube.com/watch?v=...)
<iframe src="https://www.youtube.com/embed/..."></iframe>
```

---

More about the syntax: [Obsidian help](https://obsidian.md/help/syntax)
