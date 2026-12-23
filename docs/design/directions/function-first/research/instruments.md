# Instruments that show several objects: what is new

Checked 2026-12-22. Adds to `research-aviation.md` and `research-safety-standards.md` and does not repeat them.
**[V]** read in the source. **[S]** search extract only. **[D]** calculated here. **[J]** my opinion.

## Three findings that matter most
1. **Five alerts cannot be *read* in 2 seconds, but they can be *seen*.** Kind, direction and distance for five alerts is 15 answers [D]. Road-sign practice allows 4 per message at 35 mph or more [V][iowa]. Signs are a strict comparison (read once, from afar), but count, nearest and direction should come from position, not text.
2. **A logarithmic scale draws our doubt correctly.** Nearly all our estimates run from half to double (450 ft means 225 to 900). On a log scale 450 sits in the middle and every half-to-double span is equally long. On a straight scale the middle would be 562 ft [D].
3. **Values may change live; the order may not.** Ship receivers already work this way.

## Aircraft and ships
- **A dot hides doubt.** The collision display draws aircraft as points, though the bearing can be off by more than 30 degrees. Crews are told not to turn on the picture alone [V][acas, 5.4.5]. Our wedge is more honest [J].
- **No bearing does not lower the alert.** It becomes a text line: level, distance, height, trend [V][acas, 6.12].
- **Limits and gaps are stated.** Ship radar must always show the selected range, signal when its target limit is near, show when a filter is on, write "missing" for absent data, mark where a target was lost, and draw one symbol for one ship seen by two sensors [V][imo].
- **Trend is relative to me.** On Garmin Pilot a slower aircraft ahead points backward: you are closing [V][gpilot].
- **Order.** Furuno FA-150 re-sorts every 5 s, and only after 30 s without a key press. With auto sort off, values run and the order stays [V][furuno]. Users of another program say its list rearranges too fast to find the nearest ship [V][rose].
- **Bent scale.** The KNI 415 radar altimeter has a mark every 10 ft up to 500 ft, then every 100 ft up to 2,000. A flag means "invalid" [V][kni].

## Cars and racing
- **BMW** draws an object before the tone starts; on a fault the sensor area goes dim [V][bmw]. Newer **Mercedes** show blue when ready and nothing is near, then yellow, orange, red in steps [S][merc]. "Empty" and "broken" look different.
- **iRacing's** Relative list gives gaps in seconds, with your row in gold [V][iracing]. A third-party version puts you in the middle and lights a mark on the side where a car is alongside [V][racelayer].

## What people take in
- **List beats tiles.** In a driving simulator a one-column list gave fewer glances over 2 s than a grid. The authors advise at most six items, perhaps nine in a list. Efficient glances last 0.6 to 1.6 s [V][kujala].
- **Counting.** In a 0.2 s flash, 3 to 4 items are counted almost without error; then accuracy falls [V][count]. Five is just past that, so group by ahead and behind [J].
- **Number and position, both.** With 32 drivers in a lab, the best central digital number was read exactly by 30 and 31; four pointer-only clusters by 0 to 15 [V][speedo]. In a truck simulator the number was faster for the value, the pointer for rising or falling [S][truck].
- **Position beats length; angle and area are clearly worse** for comparing amounts [V][heer].
- **Unlabelled log scales mislead.** Of 2,000 people, 41% answered a simple question correctly from a log chart, 84% from a straight one [V][lse]. It was a virus chart, not distance, but: label the marks and print the number.

## How doubt is misread
- People take the **middle** of a shaded area as the truth; a few trust the **bigger** area more. A hard edge shows extent best, a fade shows the middle best [V][hegarty].
- A widening cone was read as a **growing** storm by 70%, against 39% with single tracks [V][padilla].
- Error bars are read as **in or out**; a gradient reduces that [V][correll]. Fuzziness is among the most natural signs for "unsure", color saturation among the weakest [V][mac].
- Designers of a bus app moved the number **onto** the span, because at the screen edge people could ignore the doubt. All rows share one axis [V, design reasoning, not measured][kay].
- An electric car that showed its range with doubt kept drivers' trust (73 people) [S][jung].

## Our five-alert scene on both scales [D]
| Alert | Log scale, 100 ft to 3.2 mi | Straight scale, 0 to 3.2 mi |
|---|---|---|
| Router 100 to 300 ft | 0 to 21% | 1 to 2% |
| Radar ~450 ft (225 to 900) | 29% (16 to 43) | 3% (1 to 5) |
| Flock camera 1,050 ft | 46% | 6% |
| Report 1.3 mi / aircraft 3.2 mi | 82% / 100% | 41% / 100% |

A straight scale piles the three nearest alerts into the bottom 6%. Marks at 100, 300, 1,000 ft, 0.6, 2 and 6 mi are almost equal steps (3 to 3.3 times). The brief's example marks (100, 500, 1,000 ft, half a mile, 3 miles) are not: at equal spacing, equal doubt would change length.

## 10 rules for our screen
The sources support the principle; the exact form is my proposal [J].
1. **The first glance answers four things without reading:** how many, which is nearest, where, how far. *[iowa], [count]*
2. **Each alert's number sits on or beside its own mark,** never in a far column. *[kay], [speedo]*
3. **One log scale for all, always labelled:** 100, 300, 1,000 ft, 0.6, 2, 6 mi. *[kni], [imo] 5.10.2, [lse]*
4. **Doubt is a span with two clear ends, densest at the estimate, same thickness for all.** It never looks bigger or more dangerous than an exact alert. *[hegarty], [correll], [padilla]*
5. **You in the middle, ahead up, behind down.** Good bearing: a point. Else a wedge as wide as the doubt. Side unknown: both sides. Direction unknown: a row with its number, no place on the picture. *[acas] 5.4.5, 6.12, [racelayer]*
6. **One column, at most five rows, same fact in the same place. No tiles.** *[kujala]*
7. **Numbers run live; the order changes at most every 5 s.** A new leader is marked where it stands; only a new alert enters at once. *[furuno], [rose]*
8. **Trend is relative to the driver, arrow plus word; fixed things ahead also show seconds.** *[gpilot], [iracing], [imo] 5.28.2*
9. **Name what is missing or hidden:** "no distance", "heard 12 s ago", "+2 muted". One device, one row. *[imo] 5.24.4, 5.26.3, 5.28.4, 5.29.4, 5.30*
10. **At rest the labelled scale stays, empty and lit. When the app cannot hear, it dims and says so.** *[bmw], [merc]*

**Conflict to settle:** the brief wants five numbers and five directions in one 2 s glance. At the older file's assumed 0.25 s per look plus 0.3 s to refocus, five numbers alone take about 1.55 s [D]. It fits only if direction and kind need no separate look. Test it with people.

**Not reached:** Tesla's manual (blocked), an official iRacing layout page, any study of five objects on a phone in a car. ForeFlight: nothing new. MoTeC: nothing useful.

[iowa]: https://iowadot.gov/media/1634/download
[acas]: https://www.eurocontrol.int/archive_download/all/node/10809
[imo]: https://law.resource.org/pub/us/cfr/ibr/inc/imo/imo.msc.192.2004.pdf
[gpilot]: https://ipadpilotnews.com/2022/04/how-to-use-all-garmin-pilots-traffic-features/
[furuno]: https://videogame.manualsonline.com/manuals/mfg/furuno_usa/fa150_5.html?p=33
[rose]: https://community.rosepoint.com/t/ais-target-list-sort-order/1511
[kni]: https://www.manualslib.com/manual/69728/Honeywell-Ka-54.html?page=66
[bmw]: https://www.manualslib.com/manual/1043128/Bmw-I3.html?page=136
[merc]: https://moba.i.mercedes-benz.com/baix/cars/223.9_mbux_2020_a/en_GB/page/ID_cf1d63f509875abc354ae36551b03e49-4dec4e484f6f91f3ac190d2b52df3607-en-GB.html
[iracing]: https://support.iracing.com/support/solutions/articles/31000167257-black-box-screen-information
[racelayer]: https://oiddad.github.io/racelayer/
[kujala]: https://jyx.jyu.fi/bitstreams/8365cf77-57ce-4e2a-b380-39cf0ca6940c/download
[count]: https://www.ebi.ac.uk/europepmc/webservices/rest/PMC3241709/fullTextXML
[speedo]: https://www.mdpi.com/2076-3417/15/4/1879
[truck]: https://hal.science/hal-01678004
[heer]: https://homes.cs.washington.edu/~jheer/files/2010-MTurk-CHI.pdf
[lse]: https://blogs.lse.ac.uk/covid19/2020/05/19/the-public-doesnt-understand-logarithmic-graphs-often-used-to-portray-covid-19
[hegarty]: http://www.ualberta.ca/en/psychology/media-library/pdfs/news-and-events/news/hegarty-friedman-boone-barrett-16jepapp.pdf
[padilla]: https://www.ebi.ac.uk/europepmc/webservices/rest/PMC5626802/fullTextXML
[correll]: https://vis.mit.edu/classes/6.859/readings/pdfs/Corell-ErrorBarsConsideredHarmful.pdf
[mac]: https://geography.wisc.edu/cartography/projects/publications/MacEachrenEtAl_2012_TVCG.pdf
[kay]: https://vis.mit.edu/classes/6.859/readings/pdfs/Kay-WhenishIsMyBus.pdf
[jung]: https://interplay.infosci.cornell.edu/displayed-uncertainty
