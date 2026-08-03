#!/usr/bin/env python3
"""
Generates the bundled prompt packs in `app/src/main/assets/themes/`.

Why a generator rather than a checked-in wall of text: each theme needs several
hundred *distinct* prompts so the queue never repeats itself, and hand-writing
1,200+ lines is neither reviewable nor maintainable. Each theme here contributes
a hand-written curated core plus a structured vocabulary that is expanded
combinatorially.

Curated prompts are emitted first and the app serves them in order, so the posts
a user actually sees first are the hand-tuned ones; the generated long tail only
comes into play once the curated set is used up.

Run from the repo root:

    python3 tools/generate_theme_prompts.py

Determinism matters: the sampling is seeded, so re-running produces byte-identical
output and a regeneration shows up as an empty diff unless the vocabulary changed.
"""

from __future__ import annotations

import json
import random
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "app/src/main/assets/themes"

# Bumped whenever the pack format changes so the app can detect a stale cache.
PACK_VERSION = 2

TARGET_PER_THEME = 420

# Fixed seed: same vocabulary in, same file out.
SEED = 20260728


# --------------------------------------------------------------------------
# Anime
# --------------------------------------------------------------------------

ANIME_CURATED = [
    "A neon-lit Tokyo alley at night, rain-slicked pavement reflecting signage",
    "A lone student on a rooftop at golden hour, wind moving through the fence",
    "A quiet ramen counter at 2am, steam curling under a warm bulb",
    "A train crossing an elevated track above a sleeping suburb at dusk",
    "A cat sitting on a shrine step as cherry petals drift past",
    "A vending machine glowing on an empty street in heavy rain",
    "Two friends walking home along a river path, long shadows behind them",
    "A summer festival seen from a hill, lanterns strung across the valley",
    "A convenience store at midnight, the only lit thing on the block",
    "A girl holding a transparent umbrella as the first snow falls",
    "An empty classroom with curtains lifting in an afternoon breeze",
    "A bicycle left against a seawall as the tide comes in",
    "A crossing signal blinking red on a deserted intersection",
    "A bookshop aisle lit by a single hanging bulb",
    "A boy asleep on a train, forehead against the window",
    "Laundry drying on a balcony above a narrow street",
    "A payphone glowing in fog at the edge of town",
    "A koi pond scattered with fallen maple leaves",
    "A rooftop water tower silhouetted against a violet sky",
    "A cup of tea going cold beside an open notebook",
    "A crowded platform seen from inside a departing carriage",
    "Streetlights flickering on one by one along a canal",
    "A shrine gate half-swallowed by summer grass",
    "A hand reaching out of a car window into the rain",
    "An arcade at closing time, screens still glowing",
    "A hill road switchbacking into low cloud",
    "A window seat view of powerlines against a pale sky",
    "A stray dog waiting outside a shuttered shop",
    "Fireworks reflected in the still water of a bay",
    "A stairwell flooded with late afternoon light",
    "A record shop with rain streaking the front window",
    "A footbridge over train tracks at blue hour",
    "A greenhouse gone wild with overgrown plants",
    "A lighthouse beam sweeping across black water",
    "A bus shelter with one passenger and a lot of night",
    "Chalk drawings fading on wet playground concrete",
    "A ceiling fan turning slowly in a still summer room",
    "A pier stretching into mist with no visible end",
    "A cat crossing a road in front of stopped traffic",
    "An open window with wind chimes and no wind",
    "A study desk at 3am, lamp on, city dark beyond",
    "A field of pampas grass bending in an autumn gust",
    "A tunnel mouth with daylight at the far end",
    "A festival mask left on a wooden bench",
    "Rain on a bus window blurring the neon outside",
    "A rooftop garden above an indifferent skyline",
    "A vending machine's glow on a snowbank",
    "An escalator rising into white fluorescent light",
    "A harbour crane still against a sunrise",
    "A single desk lamp in an otherwise dark apartment",
]

ANIME_SUBJECTS = [
    "a lone student", "two friends", "a girl with a transparent umbrella",
    "an old shopkeeper", "a stray cat", "a boy on a bicycle",
    "a tired commuter", "a street musician", "a child chasing a paper plane",
    "a couple sharing headphones", "a delivery cyclist", "a sleeping dog",
    "a woman waiting under an awning", "a group of schoolkids",
    "a fisherman mending a net", "a night-shift worker", "a busker packing up",
    "a runner catching their breath", "an artist sketching", "a lost tourist",
    "a grandmother sweeping a step", "a teenager with a skateboard",
]

# Each setting carries its own preposition. Sharing one across the list produced
# "on a bus depot" and "on a covered market" — the sort of seam that makes a
# generated pack read as generated.
ANIME_SETTINGS = [
    "in a rain-slicked alley", "on an empty train platform",
    "on a rooftop above the city", "in a shrine courtyard",
    "on a canal footbridge", "outside a convenience store",
    "in a school corridor", "on a harbour pier", "on a hillside road",
    "in an arcade doorway", "along a bamboo path", "in a covered market",
    "on a riverbank at the edge of town", "at a bus depot",
    "beside a terraced rice field", "in a stairwell between buildings",
    "on an overgrown lot", "along a seawall promenade",
]

ANIME_LIGHT = [
    "at golden hour", "under flickering neon", "in heavy summer rain",
    "at blue hour", "under a sodium streetlight", "in drifting snow",
    "beneath a thunderhead", "in low morning fog", "under a full moon",
]

ANIME_FRAMING = [
    "shot from a low angle", "seen through a rain-streaked window",
    "framed by powerlines", "in a wide establishing shot",
    "reflected in a puddle", "seen from across the street",
    "in a tight over-the-shoulder view",
]


# --------------------------------------------------------------------------
# Fitness
# --------------------------------------------------------------------------

FITNESS_CURATED = [
    "Chalked hands gripping a loaded barbell before a heavy pull",
    "An athlete resting between sets, forearms on knees, breathing hard",
    "Early morning light across an empty squat rack",
    "A runner's shoes mid-stride on wet asphalt",
    "A skipping rope caught mid-arc in a dim gym",
    "Kettlebells lined up on a rubber floor",
    "A swimmer pushing off the wall underwater",
    "Tape being wrapped around a boxer's wrist",
    "A rowing machine handle still swinging after a set",
    "Sweat on a barbell knurling under gym lights",
    "A cyclist climbing out of the saddle on a gradient",
    "Weight plates stacked against a concrete wall",
    "A pull-up bar silhouetted against a high window",
    "Running shoes drying on a radiator",
    "A stopwatch in a coach's hand at the trackside",
    "An empty running track at first light",
    "Resistance bands anchored to a rack post",
    "A climber chalking up before a route",
    "A water bottle knocked over beside a mat",
    "Hands re-gripping mid-set on a deadlift bar",
    "A treadmill belt blurred at speed",
    "A gym chalk bowl with a single handprint",
    "An athlete stretching a shoulder against a doorframe",
    "Barbell collars sitting loose on a bench",
    "A heart-rate monitor strap left on a bench",
    "A sled loaded and waiting on turf",
    "Steam rising off a runner in cold air",
    "A yoga mat unrolled in an empty studio",
    "Boxing gloves hanging from a hook",
    "A wall clock in a gym showing 5am",
    "A weight belt cinched tight at the waist",
    "Sand kicked up on a beach sprint",
    "A foam roller beside a set of dumbbells",
    "A lifter's chalk cloud in a beam of light",
    "A bike odometer showing a long ride",
    "A pair of lifting shoes set neatly under a bench",
    "A rope climb reaching into gym rafters",
    "A trail runner cresting a ridge",
    "Hands on knees at the end of an interval",
    "A whiteboard with the day's session written up",
    "A gym door propped open to cold morning air",
    "A barbell rolled against the base of a rack",
    "An athlete taping a finger before a session",
    "A stack of towels beside a water fountain",
    "A pace clock counting down on a gym wall",
    "A rack of dumbbells in ascending order",
    "A bench press bar racked after a final set",
    "A runner's shadow long across the track",
    "A gymnast chalking the high bar",
    "An empty pool lane at dawn",
]

FITNESS_SUBJECTS = [
    "a lifter mid-set", "a runner at the turn", "a swimmer at the wall",
    "a boxer working the bag", "a rower at full drive", "a climber on an overhang",
    "a cyclist out of the saddle", "an athlete stretching",
    "a coach watching from the side", "a gymnast on the rings",
    "a sprinter in the blocks", "a lifter chalking up",
    "an athlete checking a split", "a trail runner on a descent",
    "a kettlebell swing at lockout", "a physio taping an ankle",
]

FITNESS_SETTINGS = [
    "in a spartan garage gym", "on an outdoor track", "in an empty pool hall",
    "at a chalk-dusted lifting platform", "in a boxing gym", "on a mountain trail",
    "in a hotel gym at dawn", "on a rooftop training deck",
    "in a university weight room", "on a windswept beach",
    "in a converted warehouse gym", "at a park calisthenics rig",
]

FITNESS_LIGHT = [
    "in hard side light", "under cold fluorescent tubes", "at first light",
    "in low tungsten glow", "backlit by a high window", "in overcast flat light",
    "under a single overhead lamp",
]

FITNESS_FRAMING = [
    "in tight close-up on the hands", "in a low wide shot",
    "shot from behind the shoulder", "in profile against a dark wall",
    "from directly overhead", "with heavy motion blur",
]


# --------------------------------------------------------------------------
# Tech news
# --------------------------------------------------------------------------

TECH_CURATED = [
    "An abstract representation of on-device machine learning",
    "A minimal illustration of end-to-end encryption",
    "A stylised diagram of how a CDN shortens the path to a user",
    "An abstract visual for battery efficiency in mobile chips",
    "A geometric take on data flowing through a pipeline",
    "A minimal diagram of a load balancer distributing traffic",
    "An abstract visual for caching and cache invalidation",
    "A flat illustration of public-key cryptography",
    "A stylised view of a database index speeding a lookup",
    "An abstract representation of API rate limiting",
    "A minimal visual for version control branching and merging",
    "A geometric illustration of container orchestration",
    "An abstract take on latency across undersea cables",
    "A flat diagram of a message queue absorbing a spike",
    "A minimal visual for zero-trust network access",
    "An abstract representation of garbage collection",
    "A stylised diagram of DNS resolution",
    "A geometric visual for horizontal versus vertical scaling",
    "An abstract take on training versus inference cost",
    "A minimal illustration of a race condition",
    "A flat visual for eventual consistency across replicas",
    "An abstract representation of quantisation in neural networks",
    "A stylised diagram of OAuth token exchange",
    "A minimal visual for edge computing versus centralised cloud",
    "A geometric take on lossless versus lossy compression",
    "An abstract illustration of a content-addressed store",
    "A flat diagram of a service mesh routing requests",
    "A minimal visual for immutable infrastructure",
    "An abstract representation of vector embeddings in space",
    "A stylised view of a rolling deployment",
    "A geometric illustration of sharding across nodes",
    "An abstract take on cold starts in serverless functions",
    "A minimal diagram of a write-ahead log",
    "A flat visual for differential privacy",
    "An abstract representation of memory paging",
    "A stylised diagram of TLS handshake steps",
    "A minimal visual for observability: logs, metrics, traces",
    "A geometric take on a distributed consensus vote",
    "An abstract illustration of backpressure in a stream",
    "A flat diagram of blue-green deployment",
    "A minimal visual for a bloom filter",
    "An abstract representation of copy-on-write",
    "A stylised view of a circuit breaker tripping",
    "A geometric illustration of a merkle tree",
    "An abstract take on hardware acceleration for matrix maths",
    "A minimal diagram of request retries with backoff",
    "A flat visual for feature flags gating a release",
    "An abstract representation of tail latency",
    "A stylised diagram of a webhook callback",
    "A minimal visual for idempotent operations",
]

TECH_CONCEPTS = [
    "distributed consensus", "content delivery at the edge", "model quantisation",
    "end-to-end encryption", "database sharding", "request tracing",
    "queue backpressure", "cache invalidation", "zero-downtime deploys",
    "vector search", "rate limiting", "token-based auth",
    "immutable infrastructure", "cold-start latency", "data replication",
    "schema migration", "dependency resolution", "memory allocation",
    "network partitioning", "hardware acceleration", "batch versus stream processing",
    "observability pipelines", "secret rotation", "supply-chain verification",
]

TECH_TREATMENTS = [
    "as an isometric diagram", "as a flat two-colour schematic",
    "as a minimal node-and-edge graph", "as a layered cross-section",
    "as an abstract geometric composition", "as a simplified flowchart",
    "as a grid of repeating modules", "as a single bold metaphor",
]

TECH_PALETTES = [
    "in a restrained blue and off-white palette",
    "in warm amber on charcoal",
    "in a monochrome palette with one accent colour",
    "in muted teal and sand",
    "in high-contrast black and white",
    "in soft violet on deep navy",
]

TECH_DETAILS = [
    "with generous negative space", "with thin precise linework",
    "with subtle depth and soft shadow", "with crisp geometric edges",
    "with a clear focal point", "with balanced asymmetry",
]


def expand(parts: list[list[str]], template) -> list[str]:
    """Cartesian product of vocabularies, rendered through `template`."""
    out = []

    def walk(index: int, chosen: list[str]) -> None:
        if index == len(parts):
            out.append(template(*chosen))
            return
        for value in parts[index]:
            walk(index + 1, chosen + [value])

    walk(0, [])
    return out


def build_pack(curated: list[str], generated: list[str], target: int) -> list[str]:
    """
    Curated prompts first, then a deterministic sample of the generated pool.

    Deduplicated case-insensitively while preserving order, so a generated line
    that happens to match a curated one cannot slip through — that collision is
    exactly the repetition this whole exercise exists to remove.
    """
    rng = random.Random(SEED)
    rng.shuffle(generated)

    pack: list[str] = []
    seen: set[str] = set()

    for prompt in curated + generated:
        key = " ".join(prompt.lower().split())
        if key in seen:
            continue
        seen.add(key)
        pack.append(prompt)
        if len(pack) >= target:
            break

    return pack


def anime_pack() -> list[str]:
    generated = expand(
        [ANIME_SUBJECTS, ANIME_SETTINGS, ANIME_LIGHT, ANIME_FRAMING],
        lambda subject, setting, light, framing:
            f"{subject.capitalize()} {setting} {light}, {framing}",
    )
    return build_pack(ANIME_CURATED, generated, TARGET_PER_THEME)


def fitness_pack() -> list[str]:
    generated = expand(
        [FITNESS_SUBJECTS, FITNESS_SETTINGS, FITNESS_LIGHT, FITNESS_FRAMING],
        lambda subject, setting, light, framing:
            f"{subject.capitalize()} {setting} {light}, {framing}",
    )
    return build_pack(FITNESS_CURATED, generated, TARGET_PER_THEME)


def tech_pack() -> list[str]:
    generated = expand(
        [TECH_CONCEPTS, TECH_TREATMENTS, TECH_PALETTES, TECH_DETAILS],
        lambda concept, treatment, palette, detail:
            f"An illustration of {concept} {treatment}, {palette}, {detail}",
    )
    return build_pack(TECH_CURATED, generated, TARGET_PER_THEME)


THEMES = {
    "anime": anime_pack,
    "fitness": fitness_pack,
    "tech_news": tech_pack,
}


def main() -> None:
    for theme_id, builder in THEMES.items():
        prompts = builder()

        assert len(prompts) == len(set(prompts)), f"{theme_id}: duplicates in pack"
        if len(prompts) < TARGET_PER_THEME:
            raise SystemExit(
                f"{theme_id}: vocabulary yields only {len(prompts)} unique prompts, "
                f"need {TARGET_PER_THEME}. Add more terms to its word lists."
            )

        path = ASSETS / f"{theme_id}.json"
        path.write_text(
            json.dumps(
                {"version": PACK_VERSION, "id": theme_id, "prompts": prompts},
                indent=2,
                ensure_ascii=False,
            )
            + "\n",
            encoding="utf-8",
        )
        print(f"{theme_id}: {len(prompts)} prompts -> {path.relative_to(ASSETS.parent.parent.parent.parent.parent)}")


if __name__ == "__main__":
    main()
