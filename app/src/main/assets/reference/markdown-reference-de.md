---
aliases:
  - Markdown-Hilfe
tags:
  - jtx/hilfe
---

# Markdown-Referenz

jtx Board zeigt Beschreibungen mit **Markdown** an, auch mit der Schreibweise von [Obsidian](https://obsidian.md/help/syntax). Jeder Abschnitt zeigt zuerst die Schreibweise und darunter, wie sie aussieht.

> [!tip] Zum Ausprobieren
> Kopiere ein Beispiel in eine Notiz und sieh dir an, wie es aussieht. Bei der ersten Installation legt jtx diese Referenz auch als Notiz an. Die Eigenschaften ganz oben in der Notiz (zwischen den beiden `---`) sind ausgeblendet.

## Inhalt

- [[#Überschriften]]
- [[#Absätze und Zeilenumbrüche]]
- [[#Textformatierung]]
- [[#Links]]
- [[#Einbettungen]]
- [[#Listen]]
- [[#Aufgaben]]
- [[#Zitate]]
- [[#Callouts]]
- [[#Code]]
- [[#Tabellen]]
- [[#Trennlinien]]
- [[#Fußnoten]]
- [[#Kommentare]]
- [[#Sonderzeichen maskieren]]
- [[#Tags]]
- [[#Formeln]]
- [[#Diagramme]]
- [[#HTML]]
- [[#Webseiten einbetten]]

---

## Überschriften

```md
# Überschrift 1
## Überschrift 2
### Überschrift 3
```

# Überschrift 1
## Überschrift 2
### Überschrift 3
#### Überschrift 4
##### Überschrift 5
###### Überschrift 6

---

## Absätze und Zeilenumbrüche

Eine Leerzeile beginnt einen neuen Absatz. Für einen Zeilenumbruch ohne neuen Absatz endet die Zeile mit zwei Leerzeichen (unten als `··`) oder mit `<br>`.

```md
Erste Zeile··
Zweite Zeile

Erste Zeile<br>Zweite Zeile
```

Erste Zeile  
Zweite Zeile

Erste Zeile<br>Zweite Zeile

---

## Textformatierung

```md
**fett**  *kursiv*  ***fett und kursiv***
~~durchgestrichen~~  ==markiert==  `Code`
==🔴rot== ==🟠orange== ==🟡gelb== ==🟢grün== ==🔵blau== ==🟣lila==
```

- **fett** oder __fett__
- *kursiv* oder _kursiv_
- ***fett und kursiv***
- ~~durchgestrichen~~
- ==markiert==
- **fett mit _kursivem_ Teil**
- `Code`
- Farbige Markierungen: ==🔴rot== ==🟠orange== ==🟡gelb== ==🟢grün== ==🔵blau== ==🟣lila==

---

## Links

### Links auf Notizen

Ein Link in doppelten eckigen Klammern öffnet den Eintrag mit diesem Titel. Nach `#` folgt eine Überschrift, nach `#^` ein Block, nach `|` ein eigener Text.

```md
[[Einkaufsliste]]
[[Einkaufsliste|meine Liste]]
[[Rezepte#Kuchen]]
[[#Textformatierung]]
[[#^beispiel-absatz|zum Absatz]]
[[Anleitung.pdf]]
```

- Auf eine Überschrift dieser Notiz: [[#Textformatierung]]
- Auf eine Unterüberschrift: [[#Links#Externe Links]]
- Auf einen Absatz mit Kennung: [[#^beispiel-absatz|zum Absatz]]
- Auf eine Liste mit Kennung: [[#^beispiel-liste|zur Liste]]
- Gibt es keinen Eintrag mit dem Titel, erscheint ein Hinweis: [[Diese Notiz gibt es nicht]]

### Externe Links

```md
[Obsidian-Hilfe](https://obsidian.md/help/syntax)
https://obsidian.md
<info@example.com>
```

- [Obsidian-Hilfe](https://obsidian.md/help/syntax)
- https://obsidian.md
- <info@example.com>

### Blöcke mit Kennung

Eine Kennung wie `^name` am Ende eines Absatzes macht ihn verlinkbar. In der Ansicht ist sie unsichtbar.

```md
Dieser Absatz kann verlinkt werden. ^beispiel-absatz

- Erster Punkt
- Zweiter Punkt

^beispiel-liste
```

Dieser Absatz kann verlinkt und eingebettet werden. ^beispiel-absatz

- Erster Punkt der Liste
- Zweiter Punkt der Liste

^beispiel-liste

---

## Einbettungen

Mit `!` vor einem Link erscheint der Inhalt direkt in der Notiz: eine ganze Notiz, eine Überschrift, ein Block oder ein Anhang.

```md
![[Einkaufsliste]]
![[Rezepte#Kuchen]]
![[#^beispiel-absatz]]
![[Foto.jpg|200]]
![[Foto.jpg|100x150]]
![Beschreibung|120](Foto.jpg)
![[Anleitung.pdf]]
```

Der Absatz von oben, eingebettet:

![[#^beispiel-absatz]]

Die Liste von oben, eingebettet:

![[#^beispiel-liste]]

Bilder und Dateien sucht jtx unter den Anhängen, zuerst beim Eintrag selbst, dann bei allen Einträgen. Die Zahl nach `|` ist die Breite, `100x150` legt Breite und Höhe fest.

---

## Listen

```md
- Punkt
* Punkt
+ Punkt

1. Eins
2. Zwei

1. Erste Ebene
    - Zweite Ebene
```

- Mit Minus
- Noch ein Punkt

1. Eins
2. Zwei
3. Drei

1. Erste Ebene
    - Zweite Ebene
        1. Dritte Ebene
    - Wieder zweite Ebene
2. Wieder erste Ebene

---

## Aufgaben

Antippen hakt eine Aufgabe ab oder wieder auf. Offene Aufgaben stehen oben, Unteraufgaben bleiben bei ihrer Hauptaufgabe.

```md
- [ ] Offen
- [x] Erledigt
    - [ ] Unteraufgabe
1. [ ] Nummerierte Aufgabe
- [?] Frage
- [/] In Arbeit
- [-] Abgebrochen
- [!] Wichtig
- [>] Verschoben
```

- [ ] Offen, zum Abhaken antippen
- [x] Erledigt
- [ ] Mit **Formatierung** und [[#Aufgaben|Link]]
    - [x] Unteraufgabe erledigt
    - [ ] Unteraufgabe offen

1. [ ] Nummerierte Aufgabe
2. [x] Nummeriert und erledigt

Eigene Statuszeichen:

- [?] Frage
- [/] In Arbeit
- [!] Wichtig
- [-] Abgebrochen
- [>] Verschoben

---

## Zitate

```md
> Zitat
> > Zitat im Zitat
```

> Du steigst nicht auf das Niveau deiner Ziele. Du fällst auf das Niveau deiner Systeme.
>
> — James Clear

> Erste Ebene
> > Zweite Ebene
> > > Dritte Ebene

---

## Callouts

Ein Callout ist ein Zitat, das mit `[!typ]` beginnt. Mit `-` ist es zugeklappt, mit `+` aufgeklappt, aber klappbar.

```md
> [!tip] Eigener Titel
> Inhalt mit **Formatierung**.

> [!faq]- Zugeklappt
> Erscheint nach dem Antippen.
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

> [!tip] Eigener Titel
> Im Callout geht **fett**, ==markiert==, eine Liste und Code:
> - Punkt eins
> - [ ] Aufgabe im Callout
>
> ```python
> print("Code im Callout")
> ```

> [!faq]- Zugeklappt (zum Öffnen antippen)
> Jetzt bin ich sichtbar.

> [!question] Kann man Callouts verschachteln?
> > [!todo] Ja.
> > > [!example] Sogar mehrfach.

---

## Code

Code im Text steht zwischen Backticks, Codeblöcke zwischen drei Backticks. Nach den ersten drei Backticks steht die Sprache für die Farbhervorhebung.

````md
Das Wort `print()` im Text.

```python
print("Hallo")
```
````

Das Wort `print()` im Text.

```python
def begruessung(name):
    # Kommentar
    return f"Hallo {name}!"
```

```javascript
const summe = [1, 2, 3].reduce((a, b) => a + b, 0);
```

---

## Tabellen

```md
| Vorname | Nachname |
| ------- | -------- |
| Max     | Planck   |
| [[#Tabellen\|Link]] | **fett** |
```

| Vorname | Nachname |
| ------- | -------- |
| Max     | Planck   |
| Marie   | Curie    |
| [[#Tabellen\|Link]] | **fett** |

Ein senkrechter Strich in einer Zelle, z. B. in einem Link mit eigenem Text, wird mit `\|` geschrieben.

---

## Trennlinien

```md
---
***
___
```

---

## Fußnoten

```md
Text mit Fußnote.[^1] Und eine direkt im Text.^[Eingebettete Fußnote.]

[^1]: Text der Fußnote.
```

Text mit Fußnote.[^1] Eine mit Namen.[^name] Und eine direkt im Text.^[Das ist eine eingebettete Fußnote.]

[^1]: Text der ersten Fußnote.
[^name]: Benannte Fußnoten werden trotzdem nummeriert.

Die Fußnoten stehen am Ende der Notiz. Antippen der Nummer springt dorthin.

---

## Kommentare

Kommentare sind nur beim Bearbeiten sichtbar.

```md
Sichtbar %%unsichtbar%% sichtbar

%%
Ganzer Block unsichtbar
%%
```

Sichtbar %%unsichtbar%% sichtbar

---

## Sonderzeichen maskieren

Ein `\` vor einem Zeichen schreibt es wörtlich.

```md
\*nicht kursiv\*
\# keine Überschrift
1986\. Ein Jahr, keine Liste.
```

\*nicht kursiv\*

\# keine Überschrift

1986\. Ein Jahr, keine Liste.

---

## Tags

Ein Tag beginnt mit `#`. Antippen zeigt alle Einträge mit dieser Kategorie.

```md
#einkauf #projekt/garten
```

- Einfach: #beispiel
- Verschachtelt: #projekt/garten
- Nur Ziffern sind kein Tag: #1984

---

## Formeln

Formeln werden in LaTeX geschrieben: zwischen einfachen `$` im Text, zwischen doppelten `$$` als eigener Block.

```md
Im Satz: $e^{i\pi} + 1 = 0$

$$
\sum_{k=1}^{n} k = \frac{n(n+1)}{2}
$$
```

Im Satz: $e^{i\pi} + 1 = 0$ und $a^2 + b^2 = c^2$. Ein Preis wie 5 $ bleibt Text.

$$
\sum_{k=1}^{n} k = \frac{n(n+1)}{2} \qquad \int_0^1 x^2 \, dx = \frac{1}{3}
$$

$$
\begin{vmatrix}a & b \\ c & d\end{vmatrix} = ad - bc
$$

---

## Diagramme

Diagramme werden mit [Mermaid](https://mermaid.js.org) beschrieben. Knoten mit der Klasse `internal-link` öffnen beim Antippen den Eintrag mit diesem Namen.

````md
```mermaid
graph TD
    Start --> Frage{Regnet es?}
    Frage -->|Ja| Lesen
    Frage -->|Nein| Garten
```
````

```mermaid
graph TD
    Start([Start]) --> Frage{Regnet es?}
    Frage -->|Ja| Lesen[Ein Buch lesen]
    Frage -->|Nein| Garten[In den Garten]
```

```mermaid
sequenceDiagram
    Sensor->>Zentrale: Es ist zu warm
    Zentrale->>Lüfter: Einschalten
    Lüfter-->>Zentrale: Läuft
```

```mermaid
pie title Beete
    "Tomaten" : 45
    "Salat" : 30
    "Kräuter" : 25
```

---

## HTML

Einige HTML-Elemente funktionieren auch:

```html
<u>unterstrichen</u> <mark>markiert</mark> H<sub>2</sub>O 5<sup>2</sup>
<kbd>Strg</kbd> <span style="color: tomato">farbig</span>
<details><summary>Mehr</summary>Versteckt</details>
```

<u>Unterstrichen</u>, <s>durchgestrichen</s>, <mark>markiert</mark>, <span style="color: tomato">farbig</span>

Wasser ist H<sub>2</sub>O, und 5<sup>2</sup> ist 25. Speichern mit <kbd>Strg</kbd> + <kbd>S</kbd>.

<details>
<summary>Mehr anzeigen</summary>
Versteckter Inhalt.
</details>

---

## Webseiten einbetten

Ein YouTube-Video oder ein Beitrag auf X erscheint als Vorschau, die beim Antippen im Browser oder in der App öffnet. Dafür braucht es eine Internetverbindung.

```md
![](https://www.youtube.com/watch?v=...)
<iframe src="https://www.youtube.com/embed/..."></iframe>
```

---

Mehr zur Schreibweise: [Obsidian-Hilfe](https://obsidian.md/help/syntax)
