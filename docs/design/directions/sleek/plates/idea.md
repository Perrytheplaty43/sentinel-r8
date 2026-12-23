# Solid road (plates, version 2)

**Idea:** the road is one flat plate from your car out of the top of the screen, and an alert turns it solid orange up to the place where the thing is; one alert alone takes everything below the car too, as one single shape.
**One big seat** holds the one number that counts: the speed while nothing is about, the distance when something is.
**Two kinds of ends:** what is measured ends square (410 ft, 225 and 900 ft), what you touch has round corners. Closing fast is the only other shape: the stretch becomes an arrow, its tip at the smallest distance.
**Reading it:** height is distance (logarithmic, one label column), left and right is the side. Exact = one 12 to 14 px dot, sign beside it. Estimate = stretch of road, solid for the leader, outlined for the rest. Side unknown = two outlines tied together with one sign.
**From Sports car:** the ten-second lane (white strip, 924 ft at 63 mph) · one straight scale · alert and place in one piece · every number large · solid orange with black figures · *Stop* apart.
**Tones (6):** #000000, #26272B road and keys, #8A8C92 scale, #B6B8BD second words, #F5F5F7, #FF6A2B. No gradient at all.
**Font:** Hanken Grotesk 500 and 600. It has no proportional figures, so draw.js closes the holes round every 1 itself.
**Thrown out:** nested boxes, white speed tile, cards for quiet alerts, trend triangles, arrows in quiet rows, dead keys in calm, menu among the driving keys.
**Tried and dropped:** rounded shoulders on the orange plate (a bottle), speed across the full width (shouts), ticks outside the road (collide with signs).
**Checked:** all 18 upright scenes with the same function, `all.html` and `all-out/`. Not designed yet: muted, passed, Bluetooth off, night, sideways. The first version is in `out/v1/`.
