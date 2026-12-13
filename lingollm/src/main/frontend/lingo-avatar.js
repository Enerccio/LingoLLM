// The tutor (LingoAvatar.java): <lingo-avatar> draws the Rive character of avatars/tutor.riv (made by
// tools/tutor_avatar.py) with Rive's low-level runtime and mixes her animations itself, every frame, instead of a state
// machine in the file.
//
// Properties set by the server:
//   state     idle | talking | thinking: what she does until told otherwise
//   reaction  "<correct|wrong|celebrate> <n>": plays the reaction once whenever the value changes (n counts up, so the
//             same reaction can play twice in a row)
//   talk      "<seconds> <n>": talks for that long whenever the value changes, then goes on with the state
//   lookX, lookY  -1..1: where she looks (left/right, up/down), 0 0 at the learner
//
// What moves:
//   - the file's own loops: idle (breathing, blinking, arms) always, speeking (lips and the letters she speaks) while
//     talking, big-smile in the happy reactions;
//   - timelines set to a point, as the file's joysticks would (the point = (value + 1) / 2 of the one second each
//     lasts): head-LR / head-TB, eyebrows-LR / eyebrows-TB and puplis-LR / puplis-TB. The page owns them (the script
//     unhooks the joysticks of the head and the brows) and eases every one towards its target.
import RiveCanvas from '@rive-app/canvas-advanced';
import wasmUrl from '@rive-app/canvas-advanced/rive.wasm?url';
import tutorUrl from './avatars/tutor.riv?url';

const ARTBOARD = 'Main_new 2';
const LOOPS = ['idle', 'speeking', 'big-smile'];
const POSES = ['head-LR', 'head-TB', 'eyebrows-LR', 'eyebrows-TB', 'puplis-LR', 'puplis-TB'];
// how fast a pose or a mix reaches its target (per second, exponential)
const EASE = 8;
const MIX_EASE = 5;

let runtime = null;
const files = new Map();

function loadRuntime() {
    if (!runtime) {
        runtime = RiveCanvas({locateFile: () => wasmUrl});
    }
    return runtime;
}

async function loadFile(rive, url) {
    if (!files.has(url)) {
        files.set(url, fetch(url)
            .then(response => response.arrayBuffer())
            .then(buffer => rive.load(new Uint8Array(buffer))));
    }
    return files.get(url);
}

// smooth noise in -1..1: two sines of unrelated periods, for her looking around while idle
function wander(t, seed) {
    return 0.6 * Math.sin(t * 0.37 + seed) + 0.4 * Math.sin(t * 0.91 + seed * 2.3);
}

// The reactions: for t seconds since the start (0..length), the targets they add to the poses and the mixes of the
// loops. The fade at the start and the end comes from the easing.
const REACTIONS = {
    correct: {
        length: 1.6,
        apply(t, pose, mix) {
            mix['big-smile'] = 1;
            pose['eyebrows-TB'] = -0.5;
            // two nods
            pose['head-TB'] = t < 1.2 ? 0.45 * Math.sin(t * Math.PI * 2 / 0.6) : 0;
        },
    },
    wrong: {
        length: 1.4,
        apply(t, pose) {
            pose['eyebrows-LR'] = -0.6;
            pose['eyebrows-TB'] = 0.4;
            // shaking the head, slower at the end
            pose['head-LR'] = t < 1.1 ? 0.35 * Math.sin(t * Math.PI * 2 / 0.55) * (1.1 - t) : 0;
            pose['puplis-TB'] = 0.25;
        },
    },
    celebrate: {
        length: 2.6,
        apply(t, pose, mix) {
            mix['big-smile'] = 1;
            pose['eyebrows-TB'] = -0.8;
            pose['head-LR'] = 0.3 * Math.sin(t * Math.PI * 2 / 1.2);
            pose['head-TB'] = -0.25;
        },
    },
};

class LingoAvatar extends HTMLElement {
    static get observedAttributes() {
        return ['state'];
    }

    constructor() {
        super();
        const root = this.attachShadow({mode: 'open'});
        root.innerHTML = '<style>:host{display:block;position:relative;aspect-ratio:1}'
            + 'canvas{position:absolute;inset:0;width:100%;height:100%}</style><canvas></canvas>';
        this._canvas = root.querySelector('canvas');
        this._state = 'idle';
        this._reaction = null;
        this._look = {x: 0, y: 0};
        this._seed = Math.random() * 100;
    }

    get state() {
        return this._state;
    }

    set state(value) {
        this._state = value || 'idle';
    }

    get reaction() {
        return this._reactionValue;
    }

    set reaction(value) {
        if (value === this._reactionValue) {
            return;
        }
        this._reactionValue = value;
        const name = String(value || '').split(' ')[0];
        if (REACTIONS[name]) {
            this._reaction = {name, start: this._clock || 0};
        }
    }

    get talk() {
        return this._talkValue;
    }

    set talk(value) {
        if (value === this._talkValue) {
            return;
        }
        this._talkValue = value;
        const seconds = parseFloat(String(value || '').split(' ')[0]);
        this._talkUntil = (this._clock || 0) + (seconds > 0 ? seconds : 0);
    }

    get lookX() {
        return this._look.x;
    }

    set lookX(value) {
        this._look.x = Math.max(-1, Math.min(1, Number(value) || 0));
    }

    get lookY() {
        return this._look.y;
    }

    set lookY(value) {
        this._look.y = Math.max(-1, Math.min(1, Number(value) || 0));
    }

    attributeChangedCallback(name, old, value) {
        if (name === 'state') {
            this.state = value;
        }
    }

    connectedCallback() {
        // properties the server set before the element was defined hide the setters: set them again through them
        for (const name of ['state', 'reaction', 'talk', 'lookX', 'lookY']) {
            if (Object.prototype.hasOwnProperty.call(this, name)) {
                const value = this[name];
                delete this[name];
                this[name] = value;
            }
        }
        this._connected = true;
        this._start();
    }

    disconnectedCallback() {
        this._connected = false;
        this._stop();
    }

    async _start() {
        const rive = await loadRuntime();
        const file = await loadFile(rive, tutorUrl);
        if (!this._connected || this._artboard) {
            return;
        }
        this._rive = rive;
        this._renderer = rive.makeRenderer(this._canvas);
        this._artboard = file.artboardByName(ARTBOARD);
        this._instances = {};
        for (const name of [...LOOPS, ...POSES]) {
            this._instances[name] = new rive.LinearAnimationInstance(this._artboard.animationByName(name), this._artboard);
        }
        this._mix = {idle: 1, speeking: 0, 'big-smile': 0};
        this._pose = Object.fromEntries(POSES.map(name => [name, 0]));
        this._clock = 0;
        this._reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        this._resize = new ResizeObserver(() => this._fit());
        this._resize.observe(this);
        this._visible = true;
        this._seen = new IntersectionObserver(entries => {
            this._visible = entries.some(entry => entry.isIntersecting);
        });
        this._seen.observe(this);
        this._fit();
        this._last = null;
        this._frame = rive.requestAnimationFrame(time => this._draw(time));
    }

    _stop() {
        if (!this._artboard) {
            return;
        }
        this._rive.cancelAnimationFrame(this._frame);
        this._resize.disconnect();
        this._seen.disconnect();
        for (const instance of Object.values(this._instances)) {
            instance.delete();
        }
        this._artboard.delete();
        this._renderer.delete();
        this._artboard = null;
    }

    _fit() {
        const ratio = window.devicePixelRatio || 1;
        const width = Math.max(1, Math.round(this.clientWidth * ratio));
        const height = Math.max(1, Math.round(this.clientHeight * ratio));
        if (this._canvas.width !== width || this._canvas.height !== height) {
            this._canvas.width = width;
            this._canvas.height = height;
        }
    }

    // the targets of the mixes and the poses at this moment
    _targets() {
        const t = this._clock;
        const calm = this._reduced ? 0.3 : 1;
        const talking = this._state === 'talking' || t < (this._talkUntil || 0);
        const mix = {idle: 1, speeking: talking ? 1 : 0, 'big-smile': 0};
        const pose = {
            'head-LR': 0.12 * calm * wander(t, this._seed) + 0.3 * this._look.x,
            'head-TB': 0.08 * calm * wander(t * 0.8, this._seed + 5) - 0.2 * this._look.y,
            'eyebrows-LR': 0,
            'eyebrows-TB': 0,
            'puplis-LR': 0.15 * calm * wander(t * 1.3, this._seed + 9) + 0.5 * this._look.x,
            'puplis-TB': -0.4 * this._look.y,
        };
        if (this._state === 'thinking') {
            // looking down at the phone, brows raised
            pose['head-TB'] = 0.35 + 0.05 * calm * wander(t, this._seed);
            pose['puplis-TB'] = 0.45;
            pose['puplis-LR'] = 0.2 * calm * wander(t * 2, this._seed);
            pose['eyebrows-TB'] = -0.3;
        } else if (talking) {
            pose['eyebrows-TB'] = -0.25 * Math.max(0, Math.sin(t * 2.1));
        }
        if (this._reaction) {
            const reaction = REACTIONS[this._reaction.name];
            const since = t - this._reaction.start;
            if (since > reaction.length) {
                this._reaction = null;
            } else {
                reaction.apply(since, pose, mix);
            }
        }
        return {mix, pose};
    }

    _draw(time) {
        const rive = this._rive;
        if (!this._artboard) {
            return;
        }
        const elapsed = this._last === null ? 0 : Math.min(0.1, (time - this._last) / 1000);
        this._last = time;
        if (this._visible) {
            this._clock += elapsed;
            const {mix, pose} = this._targets();
            const mixStep = 1 - Math.exp(-MIX_EASE * elapsed);
            const poseStep = 1 - Math.exp(-EASE * elapsed);
            for (const name of LOOPS) {
                this._mix[name] += (mix[name] - this._mix[name]) * mixStep;
                const instance = this._instances[name];
                instance.advance(elapsed);
                if (this._mix[name] > 0.01) {
                    instance.apply(Math.min(1, this._mix[name]));
                }
            }
            for (const name of POSES) {
                this._pose[name] += (pose[name] - this._pose[name]) * poseStep;
                const instance = this._instances[name];
                instance.time = (Math.max(-1, Math.min(1, this._pose[name])) + 1) / 2;
                instance.apply(1);
            }
            this._artboard.advance(elapsed);
            const renderer = this._renderer;
            renderer.clear();
            renderer.save();
            renderer.align(rive.Fit.contain, rive.Alignment.center,
                {minX: 0, minY: 0, maxX: this._canvas.width, maxY: this._canvas.height}, this._artboard.bounds);
            this._artboard.draw(renderer);
            renderer.restore();
            renderer.flush();
        }
        this._frame = rive.requestAnimationFrame(next => this._draw(next));
    }
}

if (!customElements.get('lingo-avatar')) {
    customElements.define('lingo-avatar', LingoAvatar);
}
