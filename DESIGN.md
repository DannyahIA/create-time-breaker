# Create: Time Breaker — design

Create addon about bending time with rotational force. Loosely inspired by Quantum Break (without using names or visuals from the game).

## Physical basis

Theoretical time machines in ring form:

- **Ronald Mallett**: light circulating in a ring drags spacetime along with it (frame dragging).
- **Amos Ori**: vacuum in the shape of a torus surrounded by matter.
- **Frank Tipler** (rotating cylinder) was the first idea, replaced by the ring for being more interesting to build.
- **Alcubierre** (warp bubble) is the basis of the ship engine and of the future warp engine.

## The machine: accelerator ring

### Phase A: accelerator tunnel (implemented)

The ring is a beam tube that the player runs along a tunnel, as in a real accelerator.

| Part | Function |
|---|---|
| Beam Tube | Works like Create's fluid pipes: connects to any neighbor (including above and below), turns on its own, and a loose end stays open in a straight line. Straight, it uses the model of Create's glass pipe; with a turn, the elbow pieces of the copper pipe. It has a placement helper to extend straight stretches. |
| Dipole | Bending magnet. Encases any tube (straight or turn) while keeping the openings; the wrench on a side opens or closes that side, like Create's encased pipes. |
| Quadrupole | Focusing magnet. Encases a straight horizontal tube. |
| RF Cavity | Accelerates the beam. Encases a straight horizontal tube and receives a vertical shaft (from above or from below). 8 SU per RPM. |
| Injector | Ring controller, from the outside, facing any part. Draws the beam inside the tubes. |
| Temporal Core | Phase B. Cage inside the ring that holds a mini black hole fed by the beam. |
| Containment Emitter | Phase B. In opposite pairs around the core, shaft-driven; holds the black hole. |

Encasing is clicking with the item on the tube; sneaking with the wrench removes the casing and returns the item. There is a Ponder scene ("Building an Accelerator Ring") for the parts.

### Ring rules (implemented)

- The injector follows the beam from the part in front of it, always exiting through the opening it did not enter through. The ring closes when it returns to the start with each neighbor opening toward the previous part.
- Each part of the ring has exactly two openings. Tubes that join in three or more directions become a **branch**, and the injector points where.
- The ring stays at a single Y level (a deviation up or down is reported).
- Between 12 and 1024 parts. Since the tubes turn on their own, the ring can have any shape, including round (in a staircase).
- **Turns**: every turn needs a dipole at most 2 parts away along the ring. A round ring calls for a dipole every few parts, not one on each step.
- **Focus**: at most 12 parts in a row without a quadrupole; otherwise the injector points where the beam spreads out.
- **RF cavities**: the field of each one is the speed of the shaft (zero if the network is overstressed), with a sign based on the direction of rotation. Those that spin opposite to the majority push the beam backward. **Phase synchrony** = slowest cavity / fastest cavity; the total field is multiplied by it. A stopped cavity zeroes the ring.
- **Total field** = (field in favor − field against) × synchrony.
- The goggles on the injector show state, problem with position, diameter, cavities, synchrony, inverted cavities, and field.
- With part of the ring in an unloaded chunk, the injector does not change anything until everything loads.
- The beam is drawn by a renderer of the injector: a line of light in the center of the tubes, with the corners of the staircase rounded (Chaikin's algorithm) so that a staircase ring looks round, and a bright head going around, faster the more energy there is. Blue with no effect, green at level 1, orange with sparks in the unstable zone, purple on Zero Day.

### Phase B: black hole core (stage 1 implemented)

The core holds a mini black hole. The relations are the real ones, at game scale (code in `content/core/BlackHole.java`):

- **Schwarzschild radius** rₛ = 2GM/c², here 0.5 block per unit of mass (it was 0.2 before the vessel).
- **Shadow** of 2.598 rₛ (light that passes closer falls in), **photon sphere** at 1.5 rₛ, **inner edge of the disk** (innermost stable orbit, ISCO) at 3 rₛ.
- **Hawking radiation**: loses mass at K/M² per tick, so on its own a hole of mass M lasts M³/3K. With K = 1/60000: a seed of 0.125 disappears in ~2 s, a hole of 1 mass lasts ~17 min, one of 3 lasts hours.
- **Feeding by the beam**: a beam on Zero Day feeds 1 mass in 30 s; weaker, proportionally less; below level 1, nothing.
- **Critical mass** √(K/feeding): only above it does feeding beat evaporation. The equilibrium is unstable, as in real physics: the hole needs to be seeded above the critical mass (1.25×) to grow, and if the beam weakens below what the mass needs, it shrinks faster and faster until it evaporates in a **Hawking flash**. On Day Zero the critical mass is 0.1; at the start of level 1, ~0.22.
- **Igniting**: only with containment working and the beam at level 1 or above.
- **Bondi accretion**: in open air the hole swallows the air at the rate Ṁ ∝ ρM², against Hawking loss ∝ 1/M². The two become equal at **0.5 mass**: below that the hole still evaporates, above it the air wins and it grows on its own, without the beam, until it exceeds containment and breaks free. In vacuum (ρ = 0) there is no accretion.
- **Eddington limit**: accretion does not exceed Ṁ ∝ M, because the light from the gas heating up as it falls pushes the rest of the gas outward. From 0.625 mass onward this limit applies, so growth is exponential and slow: the mass multiplies by e every **5 minutes** (the Salpeter time).

**Containment** (code in `content/core/Containment.java`): only a charged black hole (Reissner–Nordström) can be pushed by a field, and it only stays still where the forces balance.
- **Containment Emitter**: kinetic block with a shaft at the back (like the Create Motor), front facing the core, up to 16 blocks away, with nothing in between. It fires an **electron beam** at the hole, which replenishes the charge it loses through pair production and pushes that charge. 4 SU per RPM.
- The emitters work in **opposing pairs**; each axis holds what the slowest emitter in the pair can handle. One pair at 128 RPM holds 1 mass; three pairs at 256, 6. An overloaded emitter holds nothing.
- **Space**: the hole's innermost stable orbit (3 rₛ) cannot reach the nearest emitter or the vessel wall; any closer, and tidal forces would tear the block away. Capacity is the smaller of what the emitters hold and what fits in the space.
- The injector only feeds up to capacity, so the hole stops growing at it. Swallowed air cannot be refused.
- **Breaking point**: above capacity the hole is **under strain**, but the beams still hold it up to 110% of it. Past that for 2 s, it **breaks free** (see Breach). A full hole with the vessel leaking takes ~30 s to get there: time to plug the leak.

**Travel to Day Zero**: requires a **stellar** hole (at least 1 mass, so at least one pair of emitters at 128 RPM and a vessel, since above 0.5 the air would make it grow on its own) and the beam at Day Zero. The trip takes 1 mass.

**Visuals without shaders** (`BlackHoleRenderer`): black sphere the size of the shadow (2.598 rₛ, which is how a Schwarzschild hole appears from any distance), photon ring always facing the camera, accretion disk from 3 rₛ to 5 rₛ with temperature ∝ r^(−3/4) and orbits ∝ r^(−3/2) (the inside spins faster). The disk stops before the vessel wall. The core is an open cage so the hole shows inside it.

The goggles on the core show the vessel (sealed, leaking and where, or absent), the containment (capacity, each pair and whether space is the limit), the tier, the mass and the capacity, rₛ and shadow, the radius of the temporal field, a warning that the hole is swallowing air, a weak-containment warning, how long it lasts without feeding, and whether travel is already possible.

### Slowly growing breach (implemented)

When the beams give way, the hole **breaks free**, but it does not fall: it is charged, and the ring's magnetic field traps it in place, like a particle in a Penning trap. Free:
- **grows on its own** on whatever air there is (Bondi, limited by Eddington: ×e every 5 min), with no beam to feed it or regulate it;
- **swallows what is around it little by little**: each tick, 6 random blocks within the shadow + 0.5 block disappear, so the destruction spreads like a stain, like the darkness in Dimensional Doors. Each block adds 0.0001 mass. Unbreakable blocks and the core cage itself remain;
- **pulls** everything around it (see Gravity); with the vessel broken, nobody is protected;
- shakes at the center of the trap, the charge beams no longer reach it, and the hoops turn orange.

How it ends:
- **Recapture**: as soon as containment can hold its mass again (more RPM on the emitters, vessel rebuilt and larger), it returns to normal. Since it grows, the sooner the better; above 6 mass no containment holds it.
- **Drop it**: the ring's field holds up to 1 mass per 1000 beam energy. If the beam stops (redstone cut, injector removed) or the hole passes that limit, it **falls**: it passes through matter swallowing a shaft down to something unbreakable (bedrock) or the bottom of the world, pulling and swallowing whatever is nearby, and vanishes in a Hawking flash down below. Stopping the beam early is the emergency valve: the shaft comes out narrower.
- Breaking the core with a hole inside also drops it.
- Travel is blocked while it is free.

### Stage 3: Morris–Thorne–Yurtsever time machine (implemented)

Code in `content/core/Wormhole.java` and `content/travel/TimeMachine.java`.

**The physics.** A black hole trapped in the core holds a wormhole open. One mouth stays still in the core and the other is carried by the beam around the ring. By the twin paradox, the moving mouth ages less, and the two separate in time by **Δt = ∫(1 − 1/γ) dt** (Morris, Thorne and Yurtsever, 1988; Thorne is the scientific consultant on *Interstellar*).
- **Beam γ**: the beam energy is read as the kinetic energy of each proton in MeV, so γ = 1 + E/938.272. At Level 1 (1500) γ ≈ 2.6, and the mouth gains 0.62 s of separation per second; at Day Zero (7000) γ ≈ 8.5, and it gains 0.88 s per second.
- **Chronology protection** (Hawking and Thorne): the separation only grows while the machine runs, so nothing goes back to before the wormhole opened. If the black hole disappears (evaporates, breaks free or falls), the wormhole collapses, and the separation and the recording go with it.
- **Day Zero** remains another branch (a sibling universe with the same seed), reached through the black hole and not through this machine.

**The area.** The core records in the temporal journal (phase C) the **temporal field sphere**, the one the three hoops mark out, with the field radius at containment capacity, with no size limit. It keeps up to 5 min, like the ring. Changing the capacity changes the area and restarts the recording.

**The jump.** With a black hole trapped in a core inside the ring, the Temporal Discharger instead sends the sphere backward, rather than rewinding the inside of the ring. The jump reaches the oldest recording within the separation between the mouths and spends that separation. With no hole in the core, the Level 1 rewind continues as before.
1. **Departure (10 s).** The field's well deepens.
   - **From outside**, a horizon grows over the sphere, with gravitational lensing around it, until it disappears completely.
   - **From inside**, clocks slow down relative to the outside. The sky races faster and faster, up to ~400 times at the end (Miller's planet), and the light arriving from outside turns blue-shifted.
2. **Reverse timelapse.** A flash, and the field plays the journal backward, about 10 times faster, with inverted portal particles: blocks unbuild themselves, mobs and players walk backward.
   - **From outside**, the horizon shrinks revealing the area already in the past.
   - **From inside**, the sky returns to the right time.
3. Only this client's sky is touched: server time continues normally and resumes at the end.

What rewind does not touch stays the same: machines, the `rewind_immune` tag, the glass and the emitters, and Create's rotating parts.

**Goggles.**
- On the **core**: the distance between the mouths and γ, how far a discharge reaches and how much is recorded, the phase of the jump and the last jump.
- On the **injector**: they warn that a core's wormhole is open.

### Runaway singularity (sketch)

**When a hole no longer stops growing.** It grows on its own whenever accretion beats Hawking radiation, that is, above the Bondi mass of the surrounding medium: M_B = (K / (B·ρ))^(1/4).
- In **air**: 0.5 mass (the number the game already uses).
- In **rock**, ~2000 times denser: 0.5 / 2000^(1/4) ≈ **0.075**. In practice, any hole that stops inside the ground.
- Above that, with matter around it, it never stops again: the Eddington limit only makes growth slow (×e every 5 min), it does not halt it.

Today a falling hole vanishes in a flash when it hits bedrock. That is a **game shortcut, not physics**: a hole above the Bondi mass would stop there and keep eating.

**How it would work in game:** upon stopping on bedrock (or anywhere), a hole below 0.5 evaporates slowly, as it truly would (lasting at most ~2 min). Above that, it becomes a **runaway singularity** and eats an ever-larger sphere:

| Time after stopping | Mass (starting from 2) | Radius eaten |
|---|---|---|
| 5 min | 5.4 | ~8 blocks |
| 15 min | 40 | ~53 blocks |
| 30 min | 800 | ~1000 blocks |

- The scaling is exponential: if nobody does anything, it eats the world. It sits behind a server option (on / off / maximum radius).
- **Suck in the blocks around it**, like the antimatter / black hole missile from ICBM (the old mod). Instead of vanishing in place, blocks within tidal range come loose as falling blocks (entities), spiral, and are pulled into the hole. Then you see the world being torn away and sucked in. Physics: tidal forces (∝ M/r³) beat the block's cohesion before gravity swallows it; the "tear away" range is larger than the swallowing range. Limit how many blocks fly at the same time, so it does not get heavy.
- For comparison, in real physics the same hole inside Earth would take longer than the age of the universe to eat it (Giddings & Mangano, 2008), because the real Salpeter time is ~45 million years; the game compresses that into 5 minutes.

**How to contain it afterwards** (ideas, all with a physical basis):
1. **Starve it**: a vacuum vessel around it cuts off accretion. It stops growing, but only evaporates in M³/3K (60 h for one of 6), so that only buys time.
2. **Launch it into space**: it is charged, so an electric field pushes it. A column of emitters around it works as a **mass driver**, accelerating it upward until it passes the build limit and leaves the world. It is a very Create engineering challenge: it needs force at every stage at the same time.
3. **Drain it via the Penrose process**: a spinning hole (Kerr) loses up to 29% of its mass when its rotational energy is extracted, throwing matter into the ergosphere so that part escapes with more energy than it entered with. A **Penrose Extractor** would shrink the hole while generating a lot of rotational force. It would be the mod's endgame power source.
4. **Black hole bomb** (Press & Teukolsky, 1972): a mirror around a spinning hole amplifies waves at each reflection. It is the same family as Penrose, but dangerous if the mirror holds up too long.
5. **Dump it in time**: with area travel (stage 3), take the sphere containing the hole to Day Zero. That only moves the problem elsewhere, unless the destination is a past with no matter around it.

### Vessel, rings and tiers (implemented)

**Vacuum vessel** (code in `content/core/Vessel.java`): a closed shell of **Containment Glass** around the core, with the emitters embedded in the wall (tag `timebreaker:vessel_walls`).
- The glass is **synthetic sapphire**, the material of real vacuum windows: transparent and with the blast resistance of obsidian. It requires an iron pickaxe.
- **Detection**: from the core, it floods everything that is not wall. If the flood goes more than 16 blocks from the core in any direction, the shell has a hole, and the goggles point to where: the block on the escape path with wall on both sides (a missing pane) or, if there is none, the first one beside a wall.
- **Sealed**: the hole swallows the little air inside and sits in vacuum, with no Bondi accretion. The inner radius (distance to the nearest wall) limits the hole's size by the space rule.
- **Protection**: what pulls those outside is the air rushing into the hole and close-range gravity. Behind the glass there is no rushing air, and the wall holds, so **nobody outside the vessel is pulled**. Whoever is inside still is.
- Scan every 2 s; the glass is immune to rewind.
- **Panel**: with the vessel closed, the core is out of reach (and too close to the hole). Using any vessel glass with an empty hand activates the core inside. The return from Day Zero is at the point the player departed from, and no longer on top of the chamber, which now sits inside the vessel.

**Tiers** (`BlackHole.Tier`), with the names of the real classes:

| Tier | Mass | rₛ (blocks) | Shadow (diameter) | Temporal field (radius) |
|---|---|---|---|---|
| I Micro | < 0.25 | < 0.125 | < 0.65 | < 1.3 |
| II Primordial | 0.25 to 1 | 0.125 to 0.5 | 0.65 to 2.6 | 1.3 to 5.1 |
| III Stellar | 1 to 2.5 | 0.5 to 1.25 | 2.6 to 6.5 | 5.1 to 12.8 |
| IV Intermediate | 2.5 to 4.5 | 1.25 to 2.25 | 6.5 to 11.7 | 12.8 to 23 |
| V Supermassive | 4.5 to 6 | 2.25 to 3 | 11.7 to 15.6 | 23 to 31 |

- The cap of 6 comes from the three pairs of emitters at 256 RPM. A hole of 6 needs 9 blocks of space (3 rₛ), that is, a vessel at least 19 wide.
- The disk cools with mass, T ∝ M^(−1/4): the micro burns blue-white and the supermassive glows orange.
- Traveling to Day Zero requires tier III.

**Three rings = temporal field**: they mark the sphere where clocks run 5% slower than far from the hole. From gravitational dilation 1 − √(1 − rₛ/r) = ε comes r = rₛ / (2ε − ε²) ≈ 10.26 rₛ, four times the shadow. Each ring rotates around its own axis, like an armillary sphere, and together they sweep the sphere that travel will take along (stage 3). The radius opens smoothly when the hole grows. The emitters' charge beams appear as blue rays reaching to the hole.

**Gravity** (`Gravity.java`): Newton's acceleration a = GM/r², which with rₛ = 2GM/c² becomes a = (c²/2)·rₛ/r²; in game, 1·rₛ/r² blocks/tick², with a ceiling of 0.2 and range out to where it falls to 0.004 (≈16·√rₛ blocks). Within 2 rₛ, the marginally bound orbit, whoever falls from rest can no longer escape: creatures are torn apart by the tides instantly, items and projectiles vanish, and players enter **spaghettification**. This applies to the core (respecting the vessel), to the loose hole, and to what falls in. Players move on their own client, so the attraction on the player is applied there; the server pulls the rest and decides who was captured. Players in creative and spectators are not pulled.

**Spaghettification**: a 5 s effect that holds the player (velocity, jumping and gravity zeroed, not curable with milk) and shows the fall; at the end, damage `timebreaker:spaghettification`, which ignores armor, effects and totem. Its own death message.

**The fall seen from inside** (`PlungeView` + the same lensing shader with the `Plunge` uniform), following simulations of observers falling into a black hole:
- the shadow grows from the center of the screen until it takes over everything, with the sky squeezed into a bright ring around it (the lens itself);
- the light falling in alongside arrives **blueshifted**;
- the **tides** stretch the image along the fall and squeeze it transversely;
- **aberration**: the field of view opens up and the world ahead gathers at the center; the camera rotates slowly;
- at the end, everything goes dark.
Without the shader (shaderpack or configuration), the screen turns blue and darkens.

### Stage 2: gravitational lensing (implemented, redone as a geodesic tracer)

Post-processing shader (`assets/timebreaker/shaders/program/lensing.fsh`) applied after the world and before the hand. In the first version it only displaced the image; now it does what the simulations do (Luminet 1979, the DNGR from *Interstellar*): it follows each pixel's photon back along the geodesic.

- **Pixel ray**: reconstructed in the world from the depth buffer and the inverse projection. Nothing depends on where the hole is on screen.
- **Tracing** (pixels less than ~14 rₛ from the hole): the photon's orbit lies in the plane of the ray and the hole, where the Binet equation, U'' = −U + 1.5U² with U = rₛ/r, is integrated by RK4 over the orbit angle. At each step:
  - crossed the horizon: black (the **shadow** emerges on its own, at 2.598 rₛ);
  - crossed the disk plane between 3 rₛ and the edge: adds the disk's light and continues (the disk is semitransparent);
  - traveled the scene distance (from the depth buffer): found the world, which appears with the shift its light accumulated;
  - exited far away: the light comes from the exit direction, taken from the image, or from the sky and fog color when that direction is off screen;
  - a photon that keeps circling in the photon sphere never exits: black.
- **Procedural accretion disk**, drawn by the tracer itself:
  - Shakura–Sunyaev temperature, T ∝ r^(−3/4)(1 − √(r_in/r))^(1/4), peaking at 49/36 r_in;
  - Keplerian orbit at √(rₛ/2(r − rₛ)) of the speed of light; **relativistic Doppler**, with the side coming toward you blueshifted and brighter (∝ g³) and the side moving away redshifted;
  - **gravitational redshift**, √(1 − rₛ/r);
  - turbulence bands sheared by the orbits, faster on the inside;
  - disks of larger holes are colder (T ∝ M^(−1/4));
  - outer edge between 4 and 8 rₛ, depending on the space in the vessel.
  The photon ring and the image of the disk arching over and under the shadow appear on their own.
- **Outside the traced region** the shift is applied directly, with the **extended lens**: the weak-field shift integrated along the real path, each segment weighted by the distance to the source:
  w = [√(b² + s²) − (b² − a·s)/√(b² + a²)] / 2(a + s),
  with a = distance to the point of closest approach and s = what remains from there to the source. With eye and source far away, it becomes the thin lens D_ls/D_s. For what is in front of the hole, it falls to zero. And it stays smooth with the eye beside the hole: that was where the two previous versions showed the **seam**, because they cut the effect where the point of closest approach passed through the eye.
- The total weak-field deflection uses the fourth-order series (Keeton & Petters 2005): 2/x + 15π/(16x²) + 16/(3x³) + 3465π/(1024x⁴).
- `LensingMath` mirrors the calculation in Java, and the GameTests check it:
  - agrees with the weak-field series far from the hole and grows up to the photon ring;
  - the two forms match at the switch;
  - the path weight becomes the thin lens far from the hole, vanishes in front of it, and does not jump when the point of closest approach passes through the eye.
- Only the hole with the largest apparent size gets the tracing; the others keep the geometric visual (sphere, disk and ring).
- With an Iris/Oculus shaderpack active, or with `gravitationalLensing = false` in the client configuration, the geometric visual returns.
- Limitation: the light can only come from what is already on screen; outside it, the sky color comes in.
- The fall into the hole keeps the stylized on-screen version, with the hole ahead.
- **Hoops**: energy beams bent into a ring, drawn like the beacon beam: a core with the beam texture running along the ring, inside a translucent sleeve, both in the beam's color and self-lit (`FieldHoops`).

### Field expansion: Field Regulator (implemented)

The hoops' radius is where clocks run ε slower: R = rₛ / (2ε − ε²) ≈ rₛ/2ε. Today ε is fixed at 5%, and the field stays at ~10 rₛ (at most ~31 blocks). To grow the field without growing the hole, the physical lever is **measuring smaller dilations**: with a better clock, the machine "holds" spacetime out to farther away. Real optical clocks detect gravitational dilation of 10⁻¹⁸, that of lifting the clock 1 cm off the ground.

**Field Regulator** (`FieldRegulatorBlock`, `FieldClock`): a block embedded in the vessel wall, like the emitters (counts as wall, tag `vessel_walls`), with a reference clock. The field extends as far as the dilation equals the clock's precision.
- The clock is fitted by using it on the regulator; crouching with an empty hand, it comes out. Breaking the regulator returns the clock.
- The clock only works with the **shaft behind it spinning** and the network not overloaded (2 SU per RPM). When stopped, the core's own clock applies.
- Each clock requires a **minimum tier** of hole, because below it the field signal at that distance is lost in the clock's noise. The core uses the finest clock that locks. The goggles warn when there is a better clock fitted that does not yet lock.
- Radius limited by the server option `maxFieldRadius`, defaulting to **256 blocks** (ranges from 16 to 4096).
- Clocks are items: Brass Stopwatch, Rose Quartz Oscillator, Cesium Clock, Optical Lattice Clock. Still without recipes, like the rest of the mod.

| Clock | ε | Radius | Maximum radius (6 mass) | Requires |
|---|---|---|---|---|
| Internal (without regulator) | 5% | 10 rₛ | 31 | — |
| Brass stopwatch | 1% | 50 rₛ | 150 | Tier II |
| Rose quartz oscillator | 0.25% | 200 rₛ | 600 | Tier III |
| Cesium atomic clock | 0.05% | 1000 rₛ | 3000 | Tier IV |
| Optical lattice clock | 0.01% | 5000 rₛ | 15000 | Tier V |

The old 39-block limit fell with the temporal journal (phase C): recording costs how much changes, not the size of the field, so jumps reach the entire field.

### Connected glass and reading from outside (implemented)

- **Containment Glass** uses Create's connected textures (type `OMNIDIRECTIONAL`): neighboring glass blocks become a single window, with a frame only on the outer edge. The 8×8 tile sheet is generated by script, in the layout Create expects (read from its framed glass sheet), but with our design.
- **Goggles on any glass** of a sealed vessel show the panel of the core inside (`IProxyHoveringInformation` from Create). That lets you read the hole from outside, even in the large tiers.

### Display Link (implemented)

Create's Display Link reads the machine (`content/display`, registered in `TBDisplaySources`):

- **On the injector**:
  - **Accelerator Ring**: a summary in lines, with the state of the ring (closed and how many segments, or where it breaks), the beam and the peak it reaches, the level and how much of the area is recorded.
  - **Beam Energy**: one line, for Nixie tubes and panels. Progress bar, percentage of the ring's peak, the energy or the peak.
- **On the core, or on any glass of the sealed vessel around it**, like the goggles:
  - **Temporal Core**: tier and mass of the hole (or that there is none, or that it is loose), how much the containment holds, the field radius and the wormhole, or the jump in progress.
  - **Black Hole**: one line. Bar or percentage of the containment, the mass, the Schwarzschild radius or the field radius.

### Shutdown via the accelerator (implemented)

A black hole does not "turn off": you can hold it, shrink it, or take it away. Shutdown is done by the ring itself, reducing the accelerator. It involves RPM, SU and more multiblock parts:

1. **Turn down the RF cavities**: less RPM, less field, and the beam stops rising.
2. **Recovery Cavities** (`RecoveryCavityBlock`) go on a straight tube, like the RF ones, and take energy back from the beam, like a real energy recovery linac (ERL). The speed on the value panel (−256 to 256 RPM) says how much they pull: demand = |RPM| × 0.0011 per tick. What they receive goes back to the Create network as **SU**, 4 SU per RPM, in proportion to what they manage to receive.
3. **Drainage through the wormhole**: when the recovery cavities ask for more than the RF ones provide (already including radiation), the ring covers the difference with the hole's mass. It crosses to the mouth traveling in the beam (Frolov and Novikov). One mass is worth 675 beam energy. While draining, the core is not fed.
4. **Light Ports** (`LightPortBlock`) go on the side of a dipole, outside the ring and facing outward. The bend magnets are where a synchrotron releases light, and each port lets the ring release more: the limit is 0.02 + 0.3 × ports energy per tick. A stellar mass leaves in ~28 s through four ports; with none, in ~28 min. The light comes out of each port as a white beam 48 blocks long, thicker the closer it is to the limit.
5. **End**: when the mass runs out, the hole ends in a Hawking flash.

Beam balance per tick: E += gain + supplied − loss − recovered, where supplied = min(shortfall, port limit, mass × 675) and shortfall = demand + loss − gain.

- If the RF ones provide more than is requested, the beam rises, the recovery cavities recover and the hole is not touched.
- If the recovery cavities ask for more than the ports let out, the beam falls until it goes out. Then the channel closes, the drainage stops and the hole remains trapped: stopping midway is safe.
- The pace is up to the player: recovery cavity speed and number of ports.

The cavities (RF and recovery) now stand **upright** (vertical axis, connected from above or below) or **lying down** (horizontal axis, crossing the beam). Placed from the side they lie down, and the wrench toggles them.

Goggles: on the injector, recovery cavities, ports and maximum drainage in mass/min; on the recovery cavity, how much of the request it receives; on the core, the drainage rate and the time until it empties.

One more safety layer: a **flywheel** on the emitters, which holds the hole for a few seconds if the rotation drops, giving time to react. Today only the 110% margin over capacity exists.

**Gravimeter** (proposal): an instrument to place anywhere outside the vessel. It measures gravitational acceleration and the distance to the hole and calculates the mass by M = a·r²/G, like real superconducting gravimeters. From that it derives rₛ, tier and field, and serves as a source for Create's Display Link and for comparators.

Next stage: the eras (see stage 4).

### The accelerator's own visuals (implemented)

The ring parts, the injector, the unloader, the core, the emitters and the regulator have their own pixel art and models, drawn to look like Create without reusing its textures. The first version (stainless steel, red and blue magnets, neon glow) looked like Mekanism. The current one follows Create's vocabulary:

- **Materials**: Create's palettes (grayish-green andesite, brass that darkens toward red, salmon copper, dark wood, light-blue glass) and rivets in place of noise.
- **Casings**: a chamfered frame around a recessed plank panel, with beams on the twelve edges.
- **Beam tube**: like Create's pipes, the sections join seamlessly, with one glass window per block that shows the dark interior (an inverted element, the same trick as Create's glass pipe). The brass hoops sit at the ends of the pieces the tube passes through.
- **Pieces**:
  - dipole: an electromagnet in an andesite frame, with the copper winding showing between the beams;
  - quadrupole: a brass frame with a copper coil on each of the four sides;
  - RF cavity: an octagonal copper box with brass bands;
  - recovery cavity: brass with copper bands and a lit crystal seam;
  - light port: a brass hatch with a lens;
  - injector and regulator: a brass casing;
  - emitter: an andesite casing with a copper barrel;
  - core: a brass cage with crystal corners.
- **Glow**: only the temporal energy crystals (violet, cut like Create's rose quartz) and the lenses, via `neoforge_data` with light 15.
- **Orientation**: tube-shaped pieces are modeled vertically, so the texture runs the same on all four sides, and the blockstates lay them down (x=90, then y).

Tools:

- `tools/models/blocks.py` generates the textures in `textures/block/accel/`, the models, the blockstates, and the item models.
- `tools/models/preview.py` draws the blocks isometrically from the blockstates themselves, with a z-buffer, so you can see them without opening the game. With Create's assets folder as the second argument, it puts some of its machines alongside for comparison.
- `tools/models/check.py` checks blockstates and models against the game loader's rules (element bounds, faces, resolved textures, one variant for each state combination).

### Beam (implemented)

Constants in `Beam.java`. Provisional numbers, to be balanced.

- **Redstone on the injector** injects and accelerates the beam. With no signal, the beam is safely dumped (it loses 5% per tick on top of the radiation).
- **Gain per tick** = useful field × 0.0011. **Loss per tick** (synchrotron radiation) = 4.135·10⁻⁶ × energy² / diameter.
- The beam stabilizes where gain = loss: **maximum energy = √(266 × useful field × diameter)**.
- **Useful field** = total field capped at 64 per piece (one RF cavity at 256 RPM for every 4 pieces). More cavities than that do not help.
- Since the useful field grows with the number of segments, the maximum energy grows more or less linearly with the size of the ring.

Bands:

1. **No effect** (< 1500).
2. **Level 1, rewind** (1500 to 4500): returns the area inside the ring to its state from a few minutes ago. See "Rewind" below.
3. **Unstable zone** (4500 to 7000): while injected, the beam must gain at least 0.5 per tick. If it stays below that for 5 seconds (ring too weak or cavities overloaded), the beam **escapes** the ring: a loud explosion and sparks, with no block damage. Temporal fractures will be born from this. Cutting the redstone in time saves the beam.
4. **Level 2, Day Zero** (≥ 7000): travel to the untouched world. *Not yet implemented.*

Losing the ring (breaking a segment, removing the injector) with the beam above 4500 also makes the beam escape. Below that, it just fades out.

Approximate sizes of square rings (4 × diameter − 4 pieces), with RF cavities at 256 RPM covering everything (rebalanced so Day Zero comes out at ~30 diameter):

| Diameter | Maximum energy | Result |
|---|---|---|
| 17 (64 pieces, 12 cavities at 64 RPM) | ~1860 | Level 1 |
| 17 at maximum | ~4300 | High Level 1 |
| 24 | ~6100 | Stalls in the unstable zone and escapes |
| 28 | ~7200 | Still stalls (does not accelerate enough at the top of the zone) |
| 30 | ~7700 | Crosses through to Day Zero (29 cavities, ~59k SU) |
| 40 | ~10300 | Day Zero with room to spare (39 cavities, ~80k SU) |

The goggles say what is missing for the next level: how much useful field is needed (and how much the ring has), or that the ring is too small even at maximum.

The goggles on the injector show current and maximum energy, the band, stability in the unstable zone, and warn when the ring cannot cross it. On the client, the beam appears as particles running over the ring: white, sparks in the unstable zone, and purple at Day Zero.

### Rewind (implemented)

Code in `content/rewind`.

- **Area**: all columns inside the ring (without the ring's own columns), from half a diameter below to half a diameter above it (between 4 and 16 blocks to each side). No size limit.
- **Recording**: while the ring is closed, the area is recorded in the temporal journal (phase C), which keeps the last 5 minutes (configurable in `historyMinutes`).
- **Temporal Discharger**: a new block, placed against the injector. A redstone pulse spends the entire beam and plays the area backward, as far as the range and the history allow. It does not conduct redstone, so its lever does not turn on injection.
- **Range**: 30 seconds at the start of Level 1, growing to 5 minutes at the beginning of the unstable zone (and 5 minutes from there up).
- **Immune**: the machine itself (tag `timebreaker:rewind_immune`, which modpacks can extend), Create's rotating machines (kinetic networks cannot be rebuilt from old data), and unbreakable blocks.
- **The erased future**: after rewinding, what the journal recorded inside the area between the target and the moment of the rewind is erased.
- **Failures**: not enough energy, no history (less than 1 s recorded), or a rewind already in progress. The discharger makes a failure click and the goggles show the reason.

The first version's limitations (history only in memory, entities that did not come back, chests that dropped their contents, and duplication through the inventory) were resolved by the temporal journal: whoever is inside comes back with their previous inventory.

### Phase C: temporal journal, timelapse, and the two ways back (implemented)

Inspired by the Flash: running backward in time and watching everything go back. It changes the recording foundation and adds a second mode.

**Journal instead of photos.** Recording no longer takes a photo of the area every 30 s and instead notes down what changes, in a per-dimension journal (`TimeJournal`), saved to disk with the world:
- **Blocks**: each change (position, old state, old block entity data, tick), captured by a mixin in `LevelChunk.setBlockState`. It catches everything: player, water, piston, explosion. The cost depends on how much changes, not on the size of the area, so the 39-block limit is gone.
- **Chests and other block entities**: when they change inside (mixin in `setChanged`), the previous content is noted down every 5 s.
- **Entities**: position trail every 2 ticks; who spawns and who dies or disappears (with the data, to come back alive); the state of each one every 5 s.
- **Players**: trail, inventory, health, hunger, and experience.
- The recorded areas stay registered in the journal, so recording continues even with the machine's chunk unloaded. An area only goes back to the moment when it began to be recorded without interruption.

**Timelapse.** Going back plays the journal backwards, sped up (10 times, configurable in `rewindSpeed`, from 2 to 30 s): blocks come apart in reverse order, mobs walk backwards, whoever died gets up, whoever spawned disappears. Mobs have no AI while they go back. Positions are interpolated between consecutive samples, so the movement doesn't move in jumps (at 20 times, the first version jumped).

**Mode 1: rewind the area** (Level 1 and the stage 3 jump). Everything inside the area goes back, including mobs, items on the ground, and the players inside it, with their inventory. This ends the duplication from before.

**Mode 2: go back in time** (the Flash one). The opposite: the world around the core goes back, and the temporal field stays as a bubble in the present. Whoever is inside arrives in the past with everything and remembering.
- **How**: the wrench turns the Temporal Discharger to "go back in time" (blue crystal). It needs a black hole trapped in a core inside the ring; without it, the discharge fails. The jump has the same phases as stage 3 (departure and timelapse).
- **The world**: a core with a black hole records all chunks in a radius around it (`travelRadiusChunks`, default 8, and always at least the entire field), from the bottom to the top of the world. It is this region, minus the bubble, that goes back.
- **The traveler's inventory never changes.**
- **Paradox**: what the traveler themselves did within the window stays done. The blocks they mined or placed, the mobs they killed, the items they picked up or dropped, and the chests they opened do not go back; where they touched a block, what came before their change also stays. The rest of the world goes back. That way no one duplicates anything or loses what they carry.
  - The journal knows who made each change: a block's, by the player who acted in that tick within up to 8 blocks (click, break, item use); an entity's, by who picked it up, dropped it, or killed it; a chest's, by who opened it.
- **Cost**: 1 stellar mass for every 10 thousand changes undone, taken from the hole at the start of the timelapse. A trip can spend at most 90% of the hole; if it asks for more, the discharge fails.
- Other players in the region go back along with it (`rewindOtherPlayers` turns this off).
- **Echoes**: each traveler leaves an echo, an entity with their skin, translucent like an invisible player seen up close, which retraces the path of those minutes in real time and disappears at the end. It does not collide, does not take damage, and is not saved.

Immune, as before: the machine itself (`rewind_immune`), Create's rotating parts, and contraptions.

## Day Zero (implemented)

Code in `content/travel`; dimension in `data/timebreaker/dimension/day_zero.json`.

- **Dimension** `timebreaker:day_zero`: same generator, biomes, and seed as the Overworld, so the terrain, villages, and ores are the originals. Time stands still at dawn on the first day (`fixed_time: 0`), which also leaves the surface without monsters.
- **Temporal Core**: block placed inside a ring (up to 16 blocks above or below it). Used with an empty hand, with full charge and the beam at Day Zero, it takes the player to the same X/Z in Day Zero, on top of the terrain.
- **Tether**: the trip lasts from 30 seconds (beam at 7000) to 5 minutes (beam at 9000 or more). The action bar shows the countdown. The player returns above the chamber when:
  - time runs out;
  - the beam drops below Day Zero (redstone cut, overloaded cavities);
  - they hold Shift for 3 seconds.
- **Stuck in the past**: if the machine fails (the beam escapes the ring or the injector is removed), the tether snaps and the player stays in Day Zero. A chamber built in Day Zero, with its own ring in Day Zero, takes them back to the Overworld, without a tether. Dying also brings them back, through normal respawn.
- With the injector's chunk unloaded (no one near the machine), nothing can happen to it, so only the clock counts.
- The tether is saved in the player's data and survives leaving and rejoining the game.

Known limitations (v1):

- Only the player who used the chamber travels; mobs and items stay.
- Arrival is on top of the terrain, which can be water or a tree.
- The GameTest server does not load datapack dimensions, so the trip itself has no automated test. The tether rules are tested directly (`TemporalTravel.decide`).

### Two ways to travel (planned)

The tether of up to 5 minutes is provisional: it makes no sense for the player to go and come back just because time ran out. Travel will have two forms:

1. **Area travel** (implemented, stage 4): the black hole's three hoops delimit a sphere, and everything inside it goes along to Day Zero.
2. **Personal travel with Tuned Armor**: the player builds armor tuned to the time machine. With it, they can go to Day Zero and come back. Whoever goes without it stays stuck there, and only gets out by building a machine in Day Zero or dying.

### Stage 4: area travel with the fold (implemented)

Code in `content/travel` (`FoldTransfer`, `FoldEntity`, `FoldCheck`).

- **How**: the wrench takes the Temporal Discharger to the third mode, golden crystal (the first aurora). A discharge folds the core's entire field to the same place in the other world: from the present to Day Zero, or from Day Zero back home.
- **Requires**: the beam in Day Zero, a stellar hole (the fold consumes 1 mass, like personal travel) and **the hoops enclosing the entire machine**: each piece of the ring, the injector, the discharger, the core, the emitters and the corners of the vessel. If any is left outside, the discharge fails and the injector goggles show where. The fold field reaches up to `maxFoldRadius` (default 64 blocks).
- **The fold**, like the jump to hyperspace:
  1. **Departure** (10 s): the horizon grows over the sphere until it covers it, as in stage 3. The other world already begins to load (and, in an untouched past, to generate) around it.
  2. **Crossing**, hidden behind the horizon: the sphere is read all at once and settled into the other world in batches of 40 thousand blocks per tick, with block entity data. Create's rotating machines arrive without the old network and connect to the one they find. Whatever was already at the arrival location is taken over by the sphere. Afterwards, everything that moves goes along, in the same place, players included. Finally, the sphere is emptied where it was.
  3. **Collapse**: the horizon falls in on itself until it becomes a point, the sphere descending down the throat of the wormhole. Flash, boom and shockwave. **A spherical crater remains.**
  4. **Arrival**: in the other world, a point of light at the core's location opens up to the size of the sphere and disappears, revealing the area. Those who crossed see the light from inside and the screen brightens.
- The machine goes along, so the way back is to turn it on again there: beam in Day Zero and another stellar mass. The two sides of the wormhole ended up in different worlds, so it starts over from scratch on arrival. No tether: whoever went with the area returns with it.
- The GameTest server does not load Day Zero, so the transfer is tested within a single world, displaced upward.
- **Eras** (later): the Morris–Thorne–Yurtsever machine only reaches times after it exists. It records copies of the surrounding chunks (for example, one per game day) in a past dimension, and travel chooses the era. Day Zero remains era 0, the world from the seed.

### Paradoxes

- **Aging**: what is left in the past appears in the present aged (sapling becomes tree, copper oxidizes, buried chest changes contents).
- **Causality**: mining in the past a block that still exists in the present makes it disappear from the present as well. It only pays off to return to already-mined areas.

## Temporal fractures

The mod's risk (equivalent to pollution or the reactor melting down). Overload during a trip opens a fracture: frozen mobs, still water, blocks flickering between states, machines repeating the last seconds. Contained with stabilizers.

## Ship temporal engine (Create Aeronautics)

Endgame. The machine goes along with the player, so there is no counter nor risk of getting stuck.

- The engine creates a **bubble** around itself. Inside it nothing changes.
- Blocks outside the bubble **regress**: the mod reads recipes in reverse (glass → sand, planks → logs, iron → raw iron). It works on its own with blocks from any mod.
- Not everything is loss: oxidized copper becomes new copper again.
- Deep jump: blocks outside the bubble placed after the destination date disappear.
- Bubble cost grows with volume (radius³), so you cannot just use the maximum.
- **Warp engine** (later tier): the same bubble, but compressing space instead of time.

## Progression

1. Instruments and dense material.
2. Local time machines: freezing field (defense), temporal accelerator, rewinder.
3. Accelerator ring and travel to Day Zero.
4. Ship temporal engine.

## Technical stack

- Minecraft 1.21.1, NeoForge 21.1.x, Create 6.0.11 (with Registrate, Ponder and Flywheel).
- Create Aeronautics and Sable run on NeoForge 1.21.1. There is no official Sable API documentation for addons; if needed, inspect the jar.
- Gradle 9.8.2 (runs on the development environment's Java 26). The mod compiles with Java 21, automatically downloaded by the Gradle toolchain.

## Roadmap

- [x] Base project with Create as a dependency
- [x] Chronal dynamo: block that consumes rotation and generates a field (replaced by the RF cavity in Phase A)
- [x] Electromagnet and detection of the ring by the injector (with GameTests)
- [x] Beam: energy, acceleration and unstable zone (with GameTests)
- [x] Level 1: rewinding the area (with GameTests)
- [x] Day Zero dimension
- [x] Chamber, travel and tether (rules with GameTests)
- [x] Phase A: accelerator tunnel with tube, dipoles, quadrupoles, RF cavities, rendered beam and Ponder (with GameTests)
- [x] Phase A.2: tubes as fluid pipes, round rings, dipole as encasement (with GameTests)
- [x] Phase B: temporal core with charge, particles and two hoops (with GameTests)
- [x] Stage 1: black hole physics (mass, Hawking, containment, rupture) and visual without shader (with GameTests)
- [x] Stage 2: gravitational lensing shader (mathematics with GameTests)
- [x] Vessel, hoops and tiers: larger black hole, tiers, containment glass vacuum vessel, charge beams, three hoops, attraction and falling into the hole (with GameTests)
- [x] Rupture that grows slowly: Eddington limit, breaking point, loose hole held by the ring field, recapture and fall (with GameTests)
- [x] Ponder package: simple assembly, Level 1 (ring of 17 rewinding a tree), Level 2 (round ring of 56 with dipoles on the curves and quadrupoles every 6 to 8 pieces), containment and vessel, tiers and rupture. Schematics generated by `tools/ponder/schematics.py`; English texts extracted from the scenes and Portuguese texts maintained by `tools/ponder/lang.py`
- [ ] Runaway singularity: a hole that stops above the Bondi mass no longer disappears and eats a growing sphere (server option); containment by starvation, mass cannon or Penrose Extractor
- [x] Stage 3: Morris–Thorne–Yurtsever time machine, hoop area, animations (with GameTests)
- [x] Visual revision: geodesic tracer with procedural disk (Doppler and gravitational redshift), extended seamless lens, hoops as energy beams
- [x] Field Regulator: hoop expansion by precision clocks, linked to the tiers (with GameTests)
- [x] Containment glass with connected textures; goggles on the glass read the core
- [x] Shutdown via the accelerator: recovery cavities (SU back), light gates, draining through the wormhole, lying cavities (with GameTests)
- [x] The accelerator's own visual: pixel art and 3D models generated by script, with isometric preview and validator
- [ ] Flywheel on the emitters: holds the hole for a few seconds if the rotation drops (proposal)
- [ ] Gravimeter: measure the hole from outside, with Display Link and comparator (proposal)
- [x] Stage 4: area travel with the fold, crater and return (with GameTests)
- [ ] Eras: copies of the world around the machine, to choose what time the fold leads to
- [ ] Tuned Armor: personal round-trip travel to Day Zero; without it, the player is trapped there (replaces the 5-minute tether)
- [ ] Ring meter: block in the style of Create's stressometer, which observes the piping and measures the radius of the accelerator and of the beam
- [x] Display Link: ring and beam energy on the injector; core and black hole on the core and on the vessel glass (with GameTests)
- [ ] Integration with Create: comparators and the rest of Create's information pieces working with the new blocks
- [x] Phase C.1: temporal journal (blocks, block entities, entities and players, on disk), timelapse and mode 1 (area), with no size limit (with GameTests)
- [x] Phase C.2: mode 2 (traveler, with paradox and cost) and echoes (with GameTests)
- [ ] Paradoxes: aging and causality
- [ ] Fractures
- [ ] Ship engine (depends on Sable)

## Open

- Check the accelerator's new models in game (for now validated only by script and by the isometric preview).
- Balancing of all the numbers.
- Ponder: scenes are missing for the travel to Day Zero, the jump through the wormhole (stage 3), the shutdown via the accelerator and stage 4.
