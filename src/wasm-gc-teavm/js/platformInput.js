/*
 * Copyright (c) 2024 lax1dude. All Rights Reserved.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 */

const platfInputName = "platformInput";

/* Treasure Client: true when the focused element is one of the overlay's own
   text inputs, so the game input handler can ignore the key and let the user
   type normally (Mod Menu search box, relay join-code fields, etc.). */
function tcOverlayInputFocused() {
	try {
		var a = document.activeElement;
		if(!a) return false;
		var tag = a.tagName;
		if(tag !== "INPUT" && tag !== "TEXTAREA" && !a.isContentEditable) return false;
		// a text box that is hidden now (the Mod Menu closed) doesn't count: Firefox keeps it focused,
		// so the game's keys went to Firefox (its "/" Quick Find took the mouse away from the game)
		if(!a.getClientRects().length) return false;
		var g = document.getElementById("tc-gui");
		if(g && g.contains(a) && !g.classList.contains("open")) return false; // closed menu (only faded out)
		var r = document.getElementById("tc-root");
		return !!(r && r.contains(a));
	} catch(e) { return false; }
}

/* True when the Treasure Client mod menu is open, so game input (keys, wheel)
   should be left to the browser / overlay instead of being consumed. */
function tcMenuOpen() {
	try {
		var g = document.getElementById("tc-gui");
		return !!(g && g.classList.contains("open"));
	} catch(e) { return false; }
}


async function initPlatformInput(inputImports) {

	const EVENT_INPUT_MOUSE = 0;
	const EVENT_INPUT_KEYBOARD = 1;
	const EVENT_INPUT_TOUCH = 2;
	const EVENT_INPUT_TOUCH_KEYBOARD = 3;
	const EVENT_INPUT_TOUCH_PASTE = 4;
	const EVENT_INPUT_FOCUS = 5;
	const EVENT_INPUT_BLUR = 6;
	const EVENT_INPUT_MOUSE_ENTER = 7;
	const EVENT_INPUT_MOUSE_EXIT = 8;
	const EVENT_INPUT_WINDOW_RESIZE = 9;
	const EVENT_INPUT_GAMEPAD = 10;

	const EVENT_MOUSE_DOWN = 0;
	const EVENT_MOUSE_UP = 1;
	const EVENT_MOUSE_MOVE = 2;
	const EVENT_MOUSE_WHEEL = 3;

	const EVENT_KEY_DOWN = 0;
	const EVENT_KEY_UP = 1;
	const EVENT_KEY_REPEAT = 2;

	const EVENT_KEY_MOD_CONTROL = 1;
	const EVENT_KEY_MOD_SHIFT = 2;
	const EVENT_KEY_MOD_ALT = 4;

	const EVENT_TOUCH_START = 0;
	const EVENT_TOUCH_MOVE = 1;
	const EVENT_TOUCH_END = 2;

	const EVENT_TOUCH_KEYBOARD_ABSOLUTE = 0;
	const EVENT_TOUCH_KEYBOARD_CODEPOINTS = 1;

	const EVENT_RESIZE_WINDOW = 1;
	const EVENT_RESIZE_VISUAL_VIEWPORT = 2;
	const EVENT_RESIZE_DPI = 4;

	const EVENT_GAMEPAD_CONNECTED = 0;
	const EVENT_GAMEPAD_DISCONNECTED = 1;

	var touchKeyboardOpenZone = null;
	var touchOffsetX = 0;
	var touchOffsetY = 0;
	var touchKeyboardForm = null;
	var touchKeyboardField = null;
	var shownTouchKeyboardEventWarning = false;
	var shownLegacyTouchKeyboardWarning = false;
	var showniOSReturnTouchKeyboardWarning = false;
	var lastTouchKeyboardEvtA = 0.0;
	var lastTouchKeyboardEvtB = 0.0;
	var lastTouchKeyboardEvtC = 0.0;

	var lastWindowWidth = -1;
	var lastWindowHeight = -1;
	var lastWindowDPI = -1.0;
	var useVisualViewport = false;
	var lastVisualViewportX = -1;
	var lastVisualViewportY = -1;
	var lastVisualViewportW = -1;
	var lastVisualViewportH = -1;

	var pointerLockSupported = false;
	var pointerLockFlag = false;
	var pointerLockWaiting = false;
	var mouseUngrabTimer = 0;
	var mouseGrabTimer = 0;
	var mouseUngrabTimeout = -1;

	var fullscreenSupported = false;
	var fullscreenQuery = null;
	var keyboardLockSupported = false;
	var lockKeys = false;

	var vsyncSupport = false;
	var vsyncTimeout = -1;

	var gamepadSupported = false;

	const currentEventListeners = {
		contextmenu: null,
		mousedown: null,
		mouseup: null,
		mousemove: null,
		mouseenter: null,
		mouseleave: null,
		touchstart: null,
		touchend: null,
		touchmove: null,
		touchcancel: null,
		gamepadconnected: null,
		gamepaddisconnected: null,
		keydown: null,
		keyup: null,
		touchKeyboardOpenZone_touchstart: null,
		touchKeyboardOpenZone_touchend: null,
		touchKeyboardOpenZone_touchmove: null,
		wheel: null,
		focus: null,
		blur: null,
		pointerlock: null,
		pointerlockerr: null,
		fullscreenChange: null
	};

	touchKeyboardOpenZone = document.createElement("div");
	touchKeyboardOpenZone.classList.add("_eaglercraftX_keyboard_open_zone");
	touchKeyboardOpenZone.style.display = "none";
	touchKeyboardOpenZone.style.position = "absolute";
	touchKeyboardOpenZone.style.backgroundColor = "transparent";
	touchKeyboardOpenZone.style.top = "0px";
	touchKeyboardOpenZone.style.left = "0px";
	touchKeyboardOpenZone.style.width = "0px";
	touchKeyboardOpenZone.style.height = "0px";
	touchKeyboardOpenZone.style.zIndex = "100";
	touchKeyboardOpenZone.style.touchAction = "pan-x pan-y";
	touchKeyboardOpenZone.style.setProperty("-webkit-touch-callout", "none");
	touchKeyboardOpenZone.style.setProperty("-webkit-tap-highlight-color", "rgba(255, 255, 255, 0)");
	parentElement.appendChild(touchKeyboardOpenZone);

	// Treasure Client: the touch offset reads the page layout (offsetLeft), which makes Chrome
	// lay the page out again. It's only needed for touches, so it's worked out on the next touch.
	var tcTouchOffsetDirty = true;
	function updateTouchOffset() {
		tcTouchOffsetDirty = true;
	}
	function tcUpdateTouchOffsetNow() {
		tcTouchOffsetDirty = false;
		touchOffsetX = 0;
		touchOffsetY = 0;
		var el = canvasElement;
		while(el && !isNaN(el.offsetLeft) && !isNaN(el.offsetTop)) {
			touchOffsetX += el.offsetLeft - el.scrollLeft;
			touchOffsetY += el.offsetTop - el.scrollTop;
			el = el.offsetParent;
		}
	}

	function tcResScale() {
		// Treasure Client: render-resolution scale (0.30..1.00). Read from localStorage
		// (mod menu writes _eaglercraft_1.12.tcres as a base64 percent). Lower = fewer
		// pixels drawn = higher FPS, with the UI/text still sharp. This is the biggest
		// FPS lever that isn't an in-game Video Setting.
		try {
			var v = window.localStorage.getItem("_eaglercraft_1.12.tcres");
			if(!v) return 1.0;
			var n = parseInt(window.atob(v), 10);
			if(isNaN(n)) return 1.0;
			if(n < 30) n = 30; if(n > 100) n = 100;
			return n / 100.0;
		} catch(e) { return 1.0; }
	}

	function reportWindowSize() {
		var newWindowDPI = window.devicePixelRatio;
		if(newWindowDPI < 0.01) newWindowDPI = 1.0;
		// apply the Treasure Client render-resolution scale to the framebuffer size
		newWindowDPI = newWindowDPI * tcResScale();
		updateTouchOffset();
		const w = parentElement.clientWidth;
		const h = parentElement.clientHeight;
		var newWindowWidth = (w * newWindowDPI) | 0;
		var newWindowHeight = (h * newWindowDPI) | 0;
		var newVisualViewportX = 0;
		var newVisualViewportY = 0;
		var newVisualViewportW = newWindowWidth;
		var newVisualViewportH = newWindowHeight;
		if(useVisualViewport) {
			const vv = window.visualViewport;
			const scale = vv.scale;
			newVisualViewportX = (vv.pageLeft * newWindowDPI * scale);
			newVisualViewportY = (vv.pageTop * newWindowDPI * scale);
			newVisualViewportW = (vv.width * newWindowDPI * scale);
			newVisualViewportH = (vv.height * newWindowDPI * scale);
			if(newVisualViewportW < 1) newVisualViewportW = 1;
			if(newVisualViewportH < 1) newVisualViewportH = 1;
			if(newVisualViewportX < 0) {
				newVisualViewportW += newVisualViewportX;
				newVisualViewportX = 0;
			}else if(newVisualViewportX >= newWindowWidth) {
				newVisualViewportX = newWindowWidth - 1;
			}
			if(newVisualViewportY < 0) {
				newVisualViewportH += newVisualViewportY;
				newVisualViewportY = 0;
			}else if(newVisualViewportY >= newWindowHeight) {
				newVisualViewportY = newWindowHeight - 1;
			}
			if((newVisualViewportX + newVisualViewportW) > newWindowWidth) {
				newVisualViewportW = newWindowWidth - newVisualViewportX;
			}
			if((newVisualViewportY + newVisualViewportH) > newWindowHeight) {
				newVisualViewportH = newWindowHeight - newVisualViewportY;
			}
		}
		const eventData = {
			"eventTypeMask": 0
		};
		if(lastWindowDPI !== newWindowDPI) {
			lastWindowDPI = newWindowDPI;
			eventData["eventTypeMask"] |= EVENT_RESIZE_DPI;
			eventData["windowDPI"] = newWindowDPI;
		}
		if(lastWindowWidth !== newWindowWidth || lastWindowHeight !== newWindowHeight) {
			lastWindowWidth = newWindowWidth;
			lastWindowHeight = newWindowHeight;
			eventData["eventTypeMask"] |= EVENT_RESIZE_WINDOW;
			eventData["windowWidth"] = newWindowWidth;
			eventData["windowHeight"] = newWindowHeight;
		}
		if(lastVisualViewportX !== newVisualViewportX || lastVisualViewportY !== newVisualViewportY
				|| lastVisualViewportW !== newVisualViewportW || lastVisualViewportH !== newVisualViewportH) {
			lastVisualViewportX = newVisualViewportX;
			lastVisualViewportY = newVisualViewportY;
			lastVisualViewportW = newVisualViewportW;
			lastVisualViewportH = newVisualViewportH;
			eventData["eventTypeMask"] |= EVENT_RESIZE_VISUAL_VIEWPORT;
			eventData["visualViewportX"] = newVisualViewportX;
			eventData["visualViewportY"] = newVisualViewportY;
			eventData["visualViewportW"] = newVisualViewportW;
			eventData["visualViewportH"] = newVisualViewportH;
		}
		if(eventData["eventTypeMask"] !== 0) {
			pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_WINDOW_RESIZE, eventData);
		}
	}

	reportWindowSize();

	// Treasure Client: the size check above runs every frame. It reads the page layout
	// (offsetLeft, clientWidth), which makes Chrome lay the page out again in the middle of the
	// game's frame whenever the overlay changed some text, and it read the resolution setting
	// from storage. Now it only runs when the page, the zoom or the resolution setting changed
	// (and once a second as a safety net).
	var tcSizeDirty = true;
	var tcSizeCheckAt = -1e9;
	var tcSizeDpr = -1.0;
	var tcResCache = -1.0;
	var tcResReadAt = -1e9;
	function tcMarkSizeDirty() {
		tcSizeDirty = true;
	}
	window.addEventListener("resize", tcMarkSizeDirty);
	window.addEventListener("scroll", tcMarkSizeDirty, true);
	document.addEventListener("fullscreenchange", tcMarkSizeDirty);
	if(window.visualViewport) {
		window.visualViewport.addEventListener("resize", tcMarkSizeDirty);
		window.visualViewport.addEventListener("scroll", tcMarkSizeDirty);
	}
	try {
		if(typeof ResizeObserver === "function") {
			new ResizeObserver(tcMarkSizeDirty).observe(parentElement);
		}
	}catch(e) {
	}
	function tcReportWindowSizeIfChanged() {
		const now = performance.now();
		if(now - tcResReadAt >= 250.0) {
			tcResReadAt = now;
			const r = tcResScale();
			if(r !== tcResCache) {
				tcResCache = r;
				tcSizeDirty = true;
			}
		}
		const dpr = window.devicePixelRatio;
		// (the page-size events above catch every real change; the safety check reads the layout,
		// so it only runs every 10 seconds)
		if(!tcSizeDirty && dpr === tcSizeDpr && now - tcSizeCheckAt < 10000.0) {
			return;
		}
		tcSizeDirty = false;
		tcSizeDpr = dpr;
		tcSizeCheckAt = now;
		reportWindowSize();
	}

	parentElement.addEventListener("contextmenu", currentEventListeners.contextmenu = function(/** Event */ evt) {
		if(evt.target === integratedServerCrashPanel) return;
		evt.preventDefault();
		evt.stopPropagation();
	});

	canvasElement.addEventListener("mousedown", /** @type {function(Event)} */ (currentEventListeners.mousedown = function(/** MouseEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		if(pointerLockSupported && pointerLockFlag && document.pointerLockElement !== canvasElement) {
			mouseSetGrabbed(1);
			return;
		}
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE, {
			"eventType": EVENT_MOUSE_DOWN,
			"posX": evt.offsetX,
			"posY": evt.offsetY,
			"button": evt.button
		});
	}));

	canvasElement.addEventListener("mouseup", /** @type {function(Event)} */ (currentEventListeners.mouseup = function(/** MouseEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE, {
			"eventType": EVENT_MOUSE_UP,
			"posX": evt.offsetX,
			"posY": evt.offsetY,
			"button": evt.button
		});
	}));

	var tcLastMouseX = 0, tcLastMouseY = 0;
	/** when the mouse was last captured: the first moves after that can be one big jump */
	var tcLockedAt = -1000;
	/** @type {Object} */
	var tcQueuedMove = null;
	canvasElement.addEventListener("mousemove", /** @type {function(Event)} */ (currentEventListeners.mousemove = function(/** MouseEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		// Treasure Client: while aiming (pointer locked) the cursor position isn't used, and reading
		// offsetX/offsetY can make the browser lay out the page again on every mouse move
		const locked = (document.pointerLockElement === canvasElement);
		const mx = evt.movementX, my = evt.movementY;
		// Treasure Client: just after the mouse is captured (clicking back in, closing a menu or chat)
		// the browser can report the whole way to the middle of the screen as one move: drop it
		if(locked && (mx > 40 || mx < -40 || my > 40 || my < -40) && performance.now() - tcLockedAt < 100) {
			return;
		}
		// Treasure Client (Ixeris-style): while aiming, a move that arrives before the game read the last one
		// is added onto it instead of queued as its own event, so fast mouse movement never piles up work for
		// the game. Big jumps stay separate so the pointer-lock jump filter still sees them.
		if(locked && tcQueuedMove !== null && mainEventQueue.lastElement === tcQueuedMove
				&& mx > -200 && mx < 200 && my > -200 && my < 200) {
			const o = tcQueuedMove["eventObj"];
			const nx = o["movementX"] + mx, ny = o["movementY"] + my;
			if(nx > -200 && nx < 200 && ny > -200 && ny < 200) {
				o["movementX"] = nx;
				o["movementY"] = ny;
				return;
			}
		}
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE, {
			"eventType": EVENT_MOUSE_MOVE,
			"posX": locked ? tcLastMouseX : (tcLastMouseX = evt.offsetX),
			"posY": locked ? tcLastMouseY : (tcLastMouseY = evt.offsetY),
			"movementX": mx,
			"movementY": my
		});
		tcQueuedMove = locked ? mainEventQueue.lastElement : null;
	}));

	canvasElement.addEventListener("mouseenter", currentEventListeners.mouseenter = function(/** Event */ evt) {
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE_ENTER, null);
	});

	canvasElement.addEventListener("mouseleave", currentEventListeners.mouseleave = function(/** Event */ evt) {
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE_EXIT, null);
	});

	/**
	 * @param {TouchList} lstIn
	 * @return {Array}
	 */
	function createTouchList(lstIn) {
		if(tcTouchOffsetDirty) tcUpdateTouchOffsetNow();
		const len = lstIn.length;
		const ret = new Array(len);
		for(var i = 0; i < len; ++i) {
			const itm = lstIn.item(i);
			ret[i] = {
				"pointX": itm.pageX - touchOffsetX,
				"pointY": itm.pageY - touchOffsetY,
				"radius": (itm.radiusX + itm.radiusY) * 0.5,
				"force": itm.force,
				"pointUID": itm.identifier
			};
		}
		return ret;
	}

	canvasElement.addEventListener("touchstart", /** @type {function(Event)} */ (currentEventListeners.touchstart = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH, {
			"eventType": EVENT_TOUCH_START,
			"changedTouches": createTouchList(evt.changedTouches),
			"targetTouches": createTouchList(evt.targetTouches)
		});
		touchCloseDeviceKeyboard();
	}));

	canvasElement.addEventListener("touchend", /** @type {function(Event)} */ (currentEventListeners.touchend = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH, {
			"eventType": EVENT_TOUCH_END,
			"changedTouches": createTouchList(evt.changedTouches),
			"targetTouches": createTouchList(evt.targetTouches)
		});
	}));

	canvasElement.addEventListener("touchmove", /** @type {function(Event)} */ (currentEventListeners.touchmove = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH, {
			"eventType": EVENT_TOUCH_MOVE,
			"changedTouches": createTouchList(evt.changedTouches),
			"targetTouches": createTouchList(evt.targetTouches)
		});
	}));

	canvasElement.addEventListener("touchcancel", /** @type {function(Event)} */ (currentEventListeners.touchcancel = function(/** TouchEvent */ evt) {
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH, {
			"eventType": EVENT_TOUCH_END,
			"changedTouches": createTouchList(evt.changedTouches),
			"targetTouches": createTouchList(evt.targetTouches)
		});
	}));

	canvasElement.addEventListener("wheel", /** @type {function(Event)} */ (currentEventListeners.wheel = function(/** WheelEvent */ evt) {
		// Treasure Client: when the mod menu is open, let the browser scroll it
		// instead of consuming the wheel as a game (hotbar) scroll.
		if(tcMenuOpen()) { return; }
		evt.preventDefault();
		evt.stopPropagation();
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_MOUSE, {
			"eventType": EVENT_MOUSE_WHEEL,
			"posX": evt.offsetX,
			"posY": evt.offsetY,
			"wheel": evt.deltaY
		});
	}));

	window.addEventListener("blur", currentEventListeners.blur = function(/** Event */ evt) {
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_BLUR, null);
	});

	window.addEventListener("focus", currentEventListeners.focus = function(/** Event */ evt) {
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_FOCUS, null);
	});

	// Treasure Client: the window's focus is checked twice a second as well. When the browser
	// missed the "focus" event (after a screenshot tool, another window or a system pop-up), the
	// game kept thinking it was in the background, and Dynamic FPS or Pause When Unfocused held
	// it at a few frames per second until something else told it otherwise.
	window.setInterval(function() {
		try {
			if(document.hasFocus()) pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_FOCUS, null);
		}catch(e) {
		}
	}, 500);

	/**
	 * @param {number} evtType
	 * @param {KeyboardEvent} evt
	 * @return {Object}
	 */
	function createKeyEvent(evtType, evt) {
		return {
			"eventType": evtType,
			"keyCode": (evt.code || null),
			"keyName": (evt.key || null),
			"legacyCode": (typeof evt.which === "number") ? evt.which : ((typeof evt.keyCode === "number") ? evt.keyCode : 0),
			"location": evt.location,
			"mods": ((evt.ctrlKey ? EVENT_KEY_MOD_CONTROL : 0)
				| (evt.shiftKey ? EVENT_KEY_MOD_SHIFT : 0)
				| (evt.metaKey ? EVENT_KEY_MOD_ALT : 0))
		};
	}

	window.addEventListener("keydown", /** @type {function(Event)} */ (currentEventListeners.keydown = function(/** KeyboardEvent */ evt) {
		// Treasure Client: if the user is typing in one of the overlay's own text
		// inputs (Mod Menu search, relay code fields), let the browser handle the
		// key and don't consume it as a game key.
		if(tcOverlayInputFocused()) { return; }
		if(!integratedServerCrashPanelShowing) {
			evt.preventDefault();
			evt.stopPropagation();
		}
		if(evt.key === "F11" && !evt.repeat) {
			toggleFullscreenImpl();
			return;
		}
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_KEYBOARD, createKeyEvent(evt.repeat ? EVENT_KEY_REPEAT : EVENT_KEY_DOWN, evt));
		if(evt.timeStamp && evt.key !== "Unidentified") lastTouchKeyboardEvtA = evt.timeStamp;
	}));

	window.addEventListener("keyup", /** @type {function(Event)} */ (currentEventListeners.keyup = function(/** KeyboardEvent */ evt) {
		if(tcOverlayInputFocused()) { return; }
		if(!integratedServerCrashPanelShowing) {
			evt.preventDefault();
			evt.stopPropagation();
		}
		pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_KEYBOARD, createKeyEvent(EVENT_KEY_UP, evt));
	}));

	touchKeyboardOpenZone.addEventListener("touchstart", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchstart = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
	}));

	touchKeyboardOpenZone.addEventListener("touchend", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchend = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
		touchOpenDeviceKeyboard();
	}));

	touchKeyboardOpenZone.addEventListener("touchmove", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchmove = function(/** TouchEvent */ evt) {
		evt.preventDefault();
		evt.stopPropagation();
	}));

	pointerLockSupported = (typeof document.exitPointerLock === "function");

	if(pointerLockSupported) {
		document.addEventListener("pointerlockchange", /** @type {function(Event)} */ (currentEventListeners.pointerlock = function(evt) {
			if(document.pointerLockElement === canvasElement) tcLockedAt = performance.now();
			window.setTimeout(function() {
				const grab = (document.pointerLockElement === canvasElement);
				if(!grab) {
					if(pointerLockFlag) {
						mouseUngrabTimer = performance.now() | 0;
					}
				}
				pointerLockFlag = grab;
			}, 60);
			pointerLockWaiting = false;
		}));
		document.addEventListener("pointerlockerror", /** @type {function(Event)} */ (currentEventListeners.pointerlockerr = function(evt) {
			pointerLockWaiting = false;
		}));
	}else {
		eagError("Pointer lock is not supported on this browser");
	}

	fullscreenSupported = (typeof document.exitFullscreen === "function");

	if(fullscreenSupported) {
		fullscreenQuery = window.matchMedia("(display-mode: fullscreen)");
		keyboardLockSupported = !!(navigator.keyboard && navigator.keyboard.lock);
		if(keyboardLockSupported) {
			fullscreenQuery.addEventListener("change", /** @type {function(Event)} */ (currentEventListeners.fullscreenChange = function(evt) {
				if(!fullscreenQuery.matches) {
					navigator.keyboard.unlock();
					lockKeys = false;
				}
			}));
		}
	}else {
		eagError("Fullscreen is not supported on this browser");
	}

	if(typeof window.visualViewport !== "undefined") {
		if(rootElement.tagName.toLowerCase() === "body") {
			useVisualViewport = true;
		}else {
			const bodyTag = document.body;
			if (Math.abs(bodyTag.clientWidth - parentElement.clientWidth) <= 10
					&& Math.abs(bodyTag.clientHeight - parentElement.clientHeight) <= 10) {
				useVisualViewport = true;
			}
		}
	}else {
		useVisualViewport = false;
	}

	if(useVisualViewport) {
		eagInfo("Note: Detected game is embedded in body, some screens may be resized to window.visualViewport instead for a better mobile experience");
	}

	// Treasure Client: waiting for the screen refresh used to start a 20 ms backup timer and cancel
	// it again on every frame (both cost time in the browser, ~2% of the game's CPU time). Now one
	// repeating check every 50 ms is the backup in case the browser stops sending refreshes.
	// Treasure Client (fix, 2026-12-16): only one screen-refresh callback is ever waiting. Each wait
	// used to ask for its own callback, and a callback wakes whichever frame is waiting when it runs.
	// When the backup check woke a frame first, its callback stayed queued; on a slow device dozens
	// piled up and ran back to back at the next refresh, each one running a whole game frame before
	// the browser could show anything: the game made 30-40 frames a second but only 1-3 reached the
	// screen, the terrain looked broken, and it lasted until a menu or rejoining broke the chain.
	// The game's own frame timing looked normal the whole time, so .lag couldn't see it.
	var tcVsyncResolve = null;
	var tcVsyncAskedAt = 0;
	var tcVsyncBackup = -1;
	var tcRafPending = false;
	var tcRafAskedAt = 0;
	function tcRafFired() {
		tcRafPending = false;
		tcVsyncDone();
	}
	function tcVsyncDone() {
		const r = tcVsyncResolve;
		if(r !== null) {
			tcVsyncResolve = null;
			r();
		}
	}
	function tcVsyncBackupCheck() {
		if(tcVsyncResolve !== null && performance.now() - tcVsyncAskedAt >= 20.0) {
			tcVsyncDone();
		}
	}
	function asyncRequestAnimationFrame() {
		return new Promise(function(resolve) {
			if(tcVsyncResolve !== null) {
				throw new Error("Main thread is already waiting for VSync!");
			}
			tcVsyncResolve = resolve;
			const tcNowMs = performance.now();
			tcVsyncAskedAt = tcNowMs;
			// (a callback still waiting from an earlier frame will wake this one: no second one;
			// after a second without it, e.g. the tab was hidden, ask again)
			if(!tcRafPending || tcNowMs - tcRafAskedAt > 1000.0) {
				tcRafPending = true;
				tcRafAskedAt = tcNowMs;
				window.requestAnimationFrame(tcRafFired);
			}
			if(tcVsyncBackup === -1) {
				tcVsyncBackup = window.setInterval(tcVsyncBackupCheck, 50);
			}
		});
	}

	try {
		await asyncRequestAnimationFrame();
		vsyncSupport = true;
	}catch(ex) {
		vsyncSupport = false;
	}

	if(!vsyncSupport) {
		eagError("VSync is not supported on this browser");
	}

	gamepadSupported = (typeof navigator.getGamepads === "function");
	if(gamepadSupported) {
		window.addEventListener("gamepadconnected", /** @type {function(Event)} */ (currentEventListeners.gamepadconnected = function(/** GamepadEvent */ evt) {
			pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_GAMEPAD, {
				"eventType": EVENT_GAMEPAD_CONNECTED
			});
		}));
		window.addEventListener("gamepaddisconnected", /** @type {function(Event)} */ (currentEventListeners.gamepaddisconnected = function(/** GamepadEvent */ evt) {
			pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_GAMEPAD, {
				"eventType": EVENT_GAMEPAD_DISCONNECTED,
				"gamepad": evt.gamepad
			});
		}));
	}else {
		eagError("Gamepad detected as unsupported!");
	}

	/**
	 * @return {boolean}
	 */
	inputImports["keyboardLayoutSupported"] = function() {
		return !!(navigator.keyboard && navigator.keyboard.getLayoutMap);
	};

	/**
	 * @return {Promise<Array>}
	 */
	async function iterateKeyboardLayoutImpl() {
		const ret = [];
		try {
			const layout = await navigator.keyboard.getLayoutMap();
			if(layout && layout["forEach"]) {
				layout["forEach"](function(/** string */ k, /** string */ v) {
					ret.push({
						"key": k,
						"value": v
					});
				});
			}
		}catch(ex) {
		}
		return ret;
	}

	inputImports["iterateKeyboardLayout"] = new WebAssembly.Suspending(iterateKeyboardLayoutImpl);

	/**
	 * @param {number} width
	 * @param {number} height
	 */
	inputImports["updateCanvasSize"] = function(width, height) {
		if(canvasElement.width !== width) {
			canvasElement.width = width;
		}
		if(canvasElement.height !== height) {
			canvasElement.height = height;
		}
	};

	function sleepPromise(ms) {
		return new Promise(function(resolve) {
			setTimeout(resolve, ms);
		});
	}

	var manualSyncTimer = 0;

	/**
	 * @param {number} fpsLimit
	 * @return {Promise}
	 */
	function syncDelay(fpsLimit) {
		if(fpsLimit > 0 && fpsLimit <= 1000) {
			const frameMillis = (1000 / fpsLimit);
			if(manualSyncTimer === 0) {
				manualSyncTimer = performance.now() + frameMillis;
			}else {
				var millis = performance.now();
				var remaining = (manualSyncTimer - millis) | 0;
				if(remaining > 0) {
					if(!runtimeOpts.useDelayOnSwap && allowImmediateContinue) {
						return immediateContinueImpl().then(function() {
							var millis0 = performance.now();
							var remaining0 = (manualSyncTimer - millis0) | 0;
							if(remaining0 > 0) {
								return sleepPromise(remaining0).then(function() {
									var millis1 = performance.now();
									if((manualSyncTimer += frameMillis) < millis1) {
										manualSyncTimer = millis1;
									}
								});
							}else if((manualSyncTimer += frameMillis) < millis0) {
								manualSyncTimer = millis0;
							}
						});
					}else {
						return sleepPromise(remaining).then(function() {
							var millis0 = performance.now();
							if((manualSyncTimer += frameMillis) < millis0) {
								manualSyncTimer = millis0;
							}
						});
					}
				}else if((manualSyncTimer += frameMillis) < millis) {
					manualSyncTimer = millis;
				}
			}
		}else {
			manualSyncTimer = 0;
		}
		
		return swapDelayImpl();
	}

	/**
	 * @param {number} fpsLimit
	 * @param {number} vsync
	 * @return {Promise}
	 */
	// Treasure Client: GPU time per frame, split into parts of the frame (sky, terrain, entities...).
	// Each part is one EXT_disjoint_timer_query; the game marks where a new part starts (tcGpuMark).
	// Results come back a few frames late; if too many are waiting, measuring pauses until they
	// catch up (it used to stop for the whole session, the "GPU not measurable" in .lag).
	const TC_GPU_PARTS = 11;
	const TC_GPU_MAX_PENDING = 80;
	const TC_GPU_SAMPLE = 6;
	const tcGpu = { tried: false, ext: null, free: [], pending: [], active: null, activePart: 0, inFrame: false,
		frame: 0, curFrame: -1, curSum: 0, curOk: true, lastUs: -1, partUs: new Float64Array(TC_GPU_PARTS), partFrames: 0 };

	function tcGpuEndActive(gl, ext) {
		if (tcGpu.active) {
			gl.endQuery(ext["TIME_ELAPSED_EXT"]);
			tcGpu.pending.push({ q: tcGpu.active, part: tcGpu.activePart, frame: tcGpu.frame });
			tcGpu.active = null;
		}
	}

	function tcGpuBeginPart(gl, ext, part) {
		if (tcGpu.pending.length >= TC_GPU_MAX_PENDING) return; // results are late: skip until they catch up
		const q = tcGpu.free.length > 0 ? tcGpu.free.pop() : gl.createQuery();
		gl.beginQuery(ext["TIME_ELAPSED_EXT"], q);
		tcGpu.active = q;
		tcGpu.activePart = part;
	}

	function tcGpuCollect(gl, ext) {
		while (tcGpu.pending.length > 0) {
			const e = tcGpu.pending[0];
			if (!gl.getQueryParameter(e.q, gl.QUERY_RESULT_AVAILABLE)) break;
			tcGpu.pending.shift();
			const ns = gl.getQueryParameter(e.q, gl.QUERY_RESULT);
			const disjoint = gl.getParameter(ext["GPU_DISJOINT_EXT"]);
			if (e.frame !== tcGpu.curFrame) {
				if (tcGpu.curFrame >= 0 && tcGpu.curOk) {
					tcGpu.lastUs = Math.floor(tcGpu.curSum / 1000);
					tcGpu.partFrames++;
				}
				tcGpu.curFrame = e.frame;
				tcGpu.curSum = 0;
				tcGpu.curOk = true;
			}
			if (disjoint) {
				tcGpu.curOk = false;
			} else {
				tcGpu.curSum += ns;
				tcGpu.partUs[e.part] += ns / 1000;
			}
			tcGpu.free.push(e.q);
		}
	}

	function tcGpuFrameEnd() {
		const gl = webglContext;
		if (!gl) return;
		if (!tcGpu.tried) {
			tcGpu.tried = true;
			try {
				tcGpu.ext = (webglGLESVer >= 300) ? gl.getExtension("EXT_disjoint_timer_query_webgl2") : null;
			} catch (e) {
				tcGpu.ext = null;
			}
		}
		const ext = tcGpu.ext;
		tcGpu.inFrame = false;
		if (!ext) return;
		try {
			tcGpuEndActive(gl, ext);
			tcGpuCollect(gl, ext);
		} catch (e) {
			tcGpu.ext = null;
			tcGpu.lastUs = -1;
		}
	}

	function tcGpuFrameBegin() {
		const gl = webglContext;
		const ext = tcGpu.ext;
		if (!gl || !ext) return;
		try {
			tcGpu.frame++;
			tcGpu.active = null;
			// Only 1 frame in TC_GPU_SAMPLE is measured: on Intel graphics each timer query makes the
			// GPU finish everything before it, and ~10 of them every frame cost real frame time.
			// .lag shows averages, so sampled frames give the same numbers.
			tcGpu.inFrame = (tcGpu.frame % TC_GPU_SAMPLE) === 0;
			if (tcGpu.inFrame) tcGpuBeginPart(gl, ext, 0);
		} catch (e) {
			tcGpu.ext = null;
			tcGpu.lastUs = -1;
		}
	}

	/**
	 * @param {number} part
	 */
	inputImports["tcGpuMark"] = function(part) {
		const gl = webglContext;
		const ext = tcGpu.ext;
		if (!gl || !ext || !tcGpu.inFrame) return;
		try {
			tcGpuEndActive(gl, ext);
			tcGpuBeginPart(gl, ext, part);
		} catch (e) {
			tcGpu.ext = null;
			tcGpu.lastUs = -1;
		}
	};

	/**
	 * @param {number} part
	 * @return {number}
	 */
	inputImports["tcGpuTakePart"] = function(part) {
		if (part < 0 || part >= TC_GPU_PARTS) return 0;
		const v = Math.floor(tcGpu.partUs[part]);
		tcGpu.partUs[part] = 0;
		return v;
	};

	/**
	 * @return {number}
	 */
	inputImports["tcGpuTakeFrames"] = function() {
		const v = tcGpu.partFrames;
		tcGpu.partFrames = 0;
		return tcGpu.ext ? v : -1;
	};

	/**
	 * @return {number}
	 */
	inputImports["tcGpuFrameUs"] = function() {
		return tcGpu.lastUs;
	};

	/**
	 * @param {number} fpsLimit
	 * @param {number} vsync
	 * @return {Promise}
	 */
	// Treasure Client: one GPU fence per frame, to know whether the graphics chip has finished
	// drawing a frame. Two are kept: the frame just sent and the one before it.
	var tcFencePrev = null, tcFenceCur = null, tcFenceBroken = false;
	// .lag: slow frames shown at once / slow frames that waited because the GPU was still busy
	const tcPace = { shown: 0, gpuBusy: 0, waited: 0 };

	function tcFenceFrameEnd() {
		const gl = webglContext;
		if (!gl || webglGLESVer < 300 || tcFenceBroken) return;
		try {
			if (tcFencePrev !== null) gl.deleteSync(tcFencePrev);
			tcFencePrev = tcFenceCur;
			tcFenceCur = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0);
			gl.flush();
		} catch (e) {
			tcFenceBroken = true;
			tcFencePrev = tcFenceCur = null;
		}
	}

	/** true: the GPU finished the frame before this one, false: still busy, null: can't tell. */
	function tcPrevFrameGpuDone() {
		const gl = webglContext;
		if (!gl || tcFenceBroken || tcFencePrev === null) return null;
		try {
			return gl.getSyncParameter(tcFencePrev, gl.SYNC_STATUS) === gl.SIGNALED;
		} catch (e) {
			tcFenceBroken = true;
			return null;
		}
	}

	/**
	 * @param {number} which
	 * @return {number}
	 */
	inputImports["tcPaceTake"] = function(which) {
		var v;
		if (which === 0) { v = tcPace.shown; tcPace.shown = 0; }
		else if (which === 1) { v = tcPace.gpuBusy; tcPace.gpuBusy = 0; }
		else { v = tcPace.waited; tcPace.waited = 0; }
		return v;
	};

	function updatePlatformAndSleepImpl(fpsLimit, vsync) {
		tcGpuFrameEnd();
		tcFenceFrameEnd();
		return updatePlatformAndSleepImpl0(fpsLimit, vsync).then(tcGpuFrameBegin);
	}

	var tcFrameStartMs = 0;
	var tcSkipped = false;
	function tcMarkFrameStart() {
		tcFrameStartMs = performance.now();
	}

	// Treasure Client: Steady FPS. Waits for screen refreshes until this frame's slot comes up
	// (slots are 1000/fps ms apart), so 30 = every 2nd refresh, 40 = 2,1,2,1 and 45 = 2,1,1.
	var tcSteadyLast = 0;
	async function tcSteadyWait(period) {
		for(;;) {
			await asyncRequestAnimationFrame();
			var now = performance.now();
			if(tcSteadyLast === 0 || now - tcSteadyLast > period * 3) {
				tcSteadyLast = now; // first frame, or far behind: start the pattern again
				return;
			}
			if(now - tcSteadyLast >= period - 4.0) {
				tcSteadyLast += period;
				if(now - tcSteadyLast > period) {
					tcSteadyLast = now; // a slow frame: don't try to catch up
				}
				return;
			}
		}
	}

	function updatePlatformAndSleepImpl0(fpsLimit, vsync) {
		window.__tcFrames = (window.__tcFrames | 0) + 1; // Treasure Client: frame count for the overlay's FPS
		tcReportWindowSizeIfChanged();
		if((typeof document.visibilityState !== "string") || (document.visibilityState === "visible")) {
			if(vsyncSupport && vsync) {
				manualSyncTimer = 0;
				// Treasure Client: adaptive VSync. A frame whose work already took longer than one
				// screen refresh has missed it; waiting for the next one too turned every slightly
				// slow frame into a 30 fps frame. Such frames are shown right away instead.
				// Only once in a row, though: always skipping let frames pile up in the browser
				// once the game fell behind, and the browser's own work then slowed the game down
				// more (the lag that built up mid-game and went away on rejoin).
				if(fpsLimit > 0 && fpsLimit < 60) {
					// Treasure Client: Steady FPS, frames on an even pattern of screen refreshes
					tcSkipped = false;
					return tcSteadyWait(1000.0 / fpsLimit).then(tcMarkFrameStart);
				}
				tcSteadyLast = 0;
				var tcNow = performance.now();
				if(tcFrameStartMs > 0 && (tcNow - tcFrameStartMs) > 16.0) {
					// This frame missed its refresh. Waiting for the next one would make it a 33 ms
					// frame (frames a little over 16.7 ms became 60 -> 40 fps). If the graphics chip
					// already finished the frame before this one, at most this frame is queued, so the
					// next one starts right away. If it is still busy, waiting is right: the GPU is
					// the limit and frames would pile up. Without fences (WebGL 1): once in a row.
					var tcGpuDone = tcPrevFrameGpuDone();
					if(tcGpuDone === true || (tcGpuDone === null && !tcSkipped)) {
						tcSkipped = true;
						tcPace.shown++;
						return swapDelayImpl().then(tcMarkFrameStart);
					}
					if(tcGpuDone === false) tcPace.gpuBusy++;
					else tcPace.waited++;
				}
				tcSkipped = false;
				return asyncRequestAnimationFrame().then(tcMarkFrameStart);
			}else {
				if(fpsLimit <= 0) {
					manualSyncTimer = 0;
					return swapDelayImpl();
				}else {
					return syncDelay(fpsLimit);
				}
			}
		}else {
			manualSyncTimer = 0;
			return sleepPromise(50);
		}
	}

	inputImports["updatePlatformAndSleep"] = new WebAssembly.Suspending(updatePlatformAndSleepImpl);

	/**
	 * @return {boolean}
	 */
	inputImports["isVSyncSupported"] = function() {
		return vsyncSupport;
	}

	/**
	 * @param {number} grab
	 */
	// Treasure Client: raw mouse movement (unadjustedMovement) is turned off everywhere. On Chromebooks it
	// sends the touchpad's unsmoothed movement (jumps got worse, 2026-11-20); on Windows (turned on for a day,
	// 2026-12-31) it skips the pointer speed and acceleration, which made aiming feel very wrong.
	// Fake big jumps are dropped by tcAcceptMove in PlatformInput.java instead.
	var tcRawFailed = true;
	function tcRequestLock() {
		if(tcRawFailed) {
			const q = canvasElement.requestPointerLock();
			if(q && q.catch) q.catch(function() {});
			return;
		}
		try {
			const p = canvasElement.requestPointerLock({ "unadjustedMovement": true });
			if(p && p.catch) p.catch(function(e) {
				if(e && e.name === "NotSupportedError") {
					tcRawFailed = true;
					try {
						const q = canvasElement.requestPointerLock();
						if(q && q.catch) q.catch(function() {});
					}catch(ex) {
					}
				}
			});
		}catch(ex) {
			tcRawFailed = true;
			canvasElement.requestPointerLock();
		}
	}

	function mouseSetGrabbed(grab) {
		if(!pointerLockSupported) return;
		pointerLockFlag = !!grab;
		const t = performance.now() | 0;
		mouseGrabTimer = t;
		if(grab) {
			pointerLockWaiting = true;
			try {
				tcRequestLock();
			}catch(ex) {
			}
			if(mouseUngrabTimeout !== -1) window.clearTimeout(mouseUngrabTimeout);
			mouseUngrabTimeout = -1;
			if(t - mouseUngrabTimer < 3000) {
				mouseUngrabTimeout = window.setTimeout(function() {
					try {
						tcRequestLock();
					}catch(ex) {
					}
				}, 3100 - (t - mouseUngrabTimer));
			}
		}else {
			if(mouseUngrabTimeout !== -1) window.clearTimeout(mouseUngrabTimeout);
			mouseUngrabTimeout = -1;
			if(!pointerLockWaiting) {
				try {
					document.exitPointerLock();
				}catch(ex) {
				}
			}
		}
	};

	inputImports["mouseSetGrabbed"] = mouseSetGrabbed;

	/**
	 * @return {boolean}
	 */
	inputImports["isMouseGrabSupported"] = function() {
		return pointerLockSupported;
	};

	/**
	 * @return {boolean}
	 */
	inputImports["isMouseGrabbed"] = function() {
		return pointerLockFlag;
	};

	/**
	 * @return {boolean}
	 */
	inputImports["isPointerLocked"] = function() {
		return pointerLockSupported && (pointerLockWaiting || document.pointerLockElement === canvasElement);
	};

	/**
	 * @return {boolean}
	 */
	inputImports["supportsFullscreen"] = function() {
		return fullscreenSupported;
	};

	function toggleFullscreenImpl() {
		if(!fullscreenSupported) return;
		if(fullscreenQuery.matches) {
			if(keyboardLockSupported) {
				try {
					navigator.keyboard.unlock();
				}catch(ex) {
				}
				lockKeys = false;
			}
			try {
				document.exitFullscreen();
			}catch(ex) {
			}
		}else {
			if(keyboardLockSupported) {
				try {
					navigator.keyboard.lock();
				}catch(ex) {
				}
				lockKeys = true;
			}
			try {
				canvasElement.requestFullscreen();
			}catch(ex) {
			}
		}
	}

	inputImports["toggleFullscreen"] = toggleFullscreenImpl;

	/**
	 * @return {boolean}
	 */
	inputImports["isFullscreen"] = function() {
		return fullscreenSupported && fullscreenQuery.matches;
	};

	function touchOpenDeviceKeyboard() {
		if(!touchIsDeviceKeyboardOpenMAYBE()) {
			if(touchKeyboardField) {
				touchKeyboardField.blur();
				touchKeyboardField.value = "";
				setTimeout(function() {
					if(touchKeyboardField) {
						if(touchKeyboardForm) {
							touchKeyboardForm.removeChild(touchKeyboardField);
						}else {
							touchKeyboardField.remove();
						}
						touchKeyboardField = null;
					}
					if(touchKeyboardForm) {
						parentElement.removeChild(touchKeyboardForm);
						touchKeyboardForm = null;
					}
				}, 10);
				return;
			}
			if(touchKeyboardForm) {
				parentElement.removeChild(touchKeyboardForm);
				touchKeyboardForm = null;
			}
			touchKeyboardForm = document.createElement("form");
			touchKeyboardForm.setAttribute("autocomplete", "off");
			touchKeyboardForm.classList.add("_eaglercraftX_text_input_wrapper");
			touchKeyboardForm.style.position = "absolute";
			touchKeyboardForm.style.top = "0px";
			touchKeyboardForm.style.left = "0px";
			touchKeyboardForm.style.right = "0px";
			touchKeyboardForm.style.bottom = "0px";
			touchKeyboardForm.style.zIndex = "-100";
			touchKeyboardForm.style.margin = "0px";
			touchKeyboardForm.style.padding = "0px";
			touchKeyboardForm.style.border = "none";
			touchKeyboardForm.addEventListener("submit", function(/** Event */ evt) {
				evt.preventDefault();
				evt.stopPropagation();
				const d = evt.timeStamp;
				if(d) {
					if(lastTouchKeyboardEvtA !== 0.0 && (d - lastTouchKeyboardEvtA) < 10.0) {
						return;
					}
					if(lastTouchKeyboardEvtB !== 0.0 && (d - lastTouchKeyboardEvtB) < 10.0) {
						return;
					}
					if(lastTouchKeyboardEvtC !== 0.0 && (d - lastTouchKeyboardEvtC) < 10.0) {
						return;
					}
				}
				if(!showniOSReturnTouchKeyboardWarning) {
					eagInfo("Note: Generating return keystroke from submit event on form, this browser probably doesn't generate keydown/beforeinput/input when enter/return is pressed on the on-screen keyboard");
					showniOSReturnTouchKeyboardWarning = true;
				}
				pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
					"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
					"absoluteCode": 0x1C, // KEY_RETURN
					"absoluteChar": 10 // '\n'
				});
			});
			touchKeyboardField = document.createElement("input");
			touchKeyboardField.type = "password";
			touchKeyboardField.value = " ";
			touchKeyboardField.classList.add("_eaglercraftX_text_input_element");
			touchKeyboardField.setAttribute("autocomplete", "off");
			touchKeyboardField.style.position = "absolute";
			touchKeyboardField.style.top = "0px";
			touchKeyboardField.style.left = "0px";
			touchKeyboardField.style.right = "0px";
			touchKeyboardField.style.bottom = "0px";
			touchKeyboardField.style.zIndex = "-100";
			touchKeyboardField.style.margin = "0px";
			touchKeyboardField.style.padding = "0px";
			touchKeyboardField.style.border = "none";
			touchKeyboardField.style.setProperty("-webkit-touch-callout", "default");
			touchKeyboardField.addEventListener("beforeinput", /** @type {function(Event)} */ (function(/** InputEvent */ evt) {
				if(touchKeyboardField !== evt.target) return;
				if(!shownTouchKeyboardEventWarning) {
					eagInfo("Note: Caught beforeinput event from on-screen keyboard, browser probably does not generate global keydown/keyup events on text fields, or does not respond to cancelling keydown");
					shownTouchKeyboardEventWarning = true;
				}
				const d = evt.timeStamp;
				if(d) {
					if(lastTouchKeyboardEvtA !== 0.0 && (d - lastTouchKeyboardEvtA) < 10.0) {
						return;
					}
					lastTouchKeyboardEvtB = d;
				}
				evt.preventDefault();
				evt.stopPropagation();
				switch(evt.inputType) {
				case "insertParagraph":
				case "insertLineBreak":
					pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
						"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
						"absoluteCode": 0x1C, // KEY_RETURN
						"absoluteChar": 10 // '\n'
					});
					break;
				case "deleteWordBackward":
				case "deleteSoftLineBackward":
				case "deleteHardLineBackward":
				case "deleteEntireSoftLine":
				case "deleteContentBackward":
				case "deleteContent":
					pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
						"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
						"absoluteCode": 0x0E, // KEY_BACK
						"absoluteChar": 0
					});
					break;
				case "deleteWordForward":
				case "deleteSoftLineForward":
				case "deleteHardLineForward":
				case "deleteContentForward":
					pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
						"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
						"absoluteCode": 0xD3, // KEY_DELETE
						"absoluteChar": 0
					});
					break;
				case "insertText":
				case "insertCompositionText":
				case "insertReplacementText": {
					const txt = evt.data;
					if(txt && txt.length > 0) {
						pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
							"eventType": EVENT_TOUCH_KEYBOARD_CODEPOINTS,
							"codepoints": txt
						});
					}
					break;
				}
				case "insertFromPaste":
				case "insertFromPasteAsQuotation":
				case "insertFromDrop":
				case "insertFromYank":
				case "insertLink": {
					const txt = evt.data;
					if(txt && txt.length > 0) {
						pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_PASTE, txt);
					}
					break;
				}
				case "historyUndo":
				case "historyRedo":
				case "deleteByDrag":
				case "deleteByCut":
					break;
				default:
					eagInfo("Ignoring InputEvent.inputType \"{}\" from on-screen keyboard", evt.inputType);
					break;
				}
			}));
			touchKeyboardField.addEventListener("input", function(/** Event */ evt) {
				if(touchKeyboardField !== evt.target) return;
				if(!shownLegacyTouchKeyboardWarning) {
					eagInfo("Note: Caught legacy input events from on-screen keyboard, browser could be outdated and doesn't support beforeinput event, or does not respond to cancelling beforeinput");
					shownLegacyTouchKeyboardWarning = true;
				}
				const d = evt.timeStamp;
				if(d) {
					if(lastTouchKeyboardEvtA !== 0.0 && (d - lastTouchKeyboardEvtA) < 10.0) {
						return;
					}
					if(lastTouchKeyboardEvtB !== 0.0 && (d - lastTouchKeyboardEvtB) < 10.0) {
						return;
					}
					lastTouchKeyboardEvtC = d;
				}
				var val = touchKeyboardField.value;
				var l = val.length;
				if(l === 0) {
					pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
						"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
						"absoluteCode": 0x0E, // KEY_BACK
						"absoluteChar": 0
					});
				}else if(l === 1) {
					pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
						"eventType": EVENT_TOUCH_KEYBOARD_CODEPOINTS,
						"codepoints": val
					});
				}else {
					val = val.trim();
					l = val.length;
					if(l === 0) {
						pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
							"eventType": EVENT_TOUCH_KEYBOARD_ABSOLUTE,
							"absoluteCode": 0x39, // KEY_SPACE
							"absoluteChar": 32
						});
					}else {
						pushEvent(EVENT_TYPE_INPUT, EVENT_INPUT_TOUCH_KEYBOARD, {
							"eventType": EVENT_TOUCH_KEYBOARD_CODEPOINTS,
							"codepoints": val.charAt(l - 1)
						});
					}
				}
				touchKeyboardField.value = " ";
				touchKeyboardField.setSelectionRange(1, 1);
			});
			touchKeyboardField.addEventListener("focus", function(/** Event */ evt) {
				if(touchKeyboardField !== evt.target) return;
				touchKeyboardField.value = " ";
				touchKeyboardField.setSelectionRange(1, 1);
			});
			touchKeyboardField.addEventListener("select", function(/** Event */ evt) {
				if(touchKeyboardField !== evt.target) return;
				evt.preventDefault();
				evt.stopPropagation();
				touchKeyboardField.value = " ";
				touchKeyboardField.setSelectionRange(1, 1);
			});
			touchKeyboardForm.appendChild(touchKeyboardField);
			parentElement.appendChild(touchKeyboardForm);
			touchKeyboardField.value = " ";
			touchKeyboardField.focus();
			touchKeyboardField.select();
			touchKeyboardField.setSelectionRange(1, 1);
		}else {
			touchCloseDeviceKeyboard();
		}
	}

	/**
	 * @param {number} x
	 * @param {number} y
	 * @param {number} w
	 * @param {number} h
	 */
	inputImports["touchSetOpenKeyboardZone"] = function(x, y, w, h) {
		if(w !== 0 && h !== 0) {
			touchKeyboardOpenZone.style.display = "block";
			touchKeyboardOpenZone.style.top = "" + ((lastWindowHeight - y - h) / lastWindowDPI) + "px";
			touchKeyboardOpenZone.style.left = "" + (x / lastWindowDPI) + "px";
			touchKeyboardOpenZone.style.width = "" + (w / lastWindowDPI) + "px";
			touchKeyboardOpenZone.style.height = "" + (h / lastWindowDPI) + "px";
		}else {
			touchKeyboardOpenZone.style.display = "none";
			touchKeyboardOpenZone.style.top = "0px";
			touchKeyboardOpenZone.style.left = "0px";
			touchKeyboardOpenZone.style.width = "0px";
			touchKeyboardOpenZone.style.height = "0px";
		}
	};

	function touchCloseDeviceKeyboard() {
		if(touchKeyboardField) {
			touchKeyboardField.blur();
			touchKeyboardField.value = "";
			const el = touchKeyboardField;
			const el2 = touchKeyboardForm;
			window.setTimeout(function() {
				if(el2 !== null) {
					el2.removeChild(el);
					el2.remove();
				}else {
					el.remove();
				}
			}, 10);
			touchKeyboardField = null;
			touchKeyboardForm = null;
		}else if(touchKeyboardForm) {
			if(parentElement) {
				parentElement.removeChild(touchKeyboardForm);
			}else {
				touchKeyboardForm.remove();
			}
			touchKeyboardForm = null;
		}
	}

	inputImports["touchCloseDeviceKeyboard"] = touchCloseDeviceKeyboard;

	function touchIsDeviceKeyboardOpenMAYBE() {
		return !!touchKeyboardField && document.activeElement === touchKeyboardField;
	}

	/**
	 * @return {boolean}
	 */
	inputImports["touchIsDeviceKeyboardOpenMAYBE"] = touchIsDeviceKeyboardOpenMAYBE;

	/**
	 * @return {boolean}
	 */
	inputImports["gamepadSupported"] = function() {
		return gamepadSupported;
	};

	/**
	 * @return {boolean}
	 */
	inputImports["isVisualViewport"] = function() {
		return useVisualViewport;
	};

	removeEventHandlers = function() {
		try {
			if(currentEventListeners.contextmenu) {
				parentElement.removeEventListener("contextmenu", /** @type {function(Event)} */ (currentEventListeners.contextmenu));
				currentEventListeners.contextmenu = null;
			}
			if(currentEventListeners.mousedown) {
				canvasElement.removeEventListener("mousedown", /** @type {function(Event)} */ (currentEventListeners.mousedown));
				currentEventListeners.mousedown = null;
			}
			if(currentEventListeners.mouseup) {
				canvasElement.removeEventListener("mouseup", /** @type {function(Event)} */ (currentEventListeners.mouseup));
				currentEventListeners.mouseup = null;
			}
			if(currentEventListeners.mousemove) {
				canvasElement.removeEventListener("mousemove", /** @type {function(Event)} */ (currentEventListeners.mousemove));
				currentEventListeners.mousemove = null;
			}
			if(currentEventListeners.mouseenter) {
				canvasElement.removeEventListener("mouseenter", /** @type {function(Event)} */ (currentEventListeners.mouseenter));
				currentEventListeners.mouseenter = null;
			}
			if(currentEventListeners.mouseleave) {
				canvasElement.removeEventListener("mouseleave", /** @type {function(Event)} */ (currentEventListeners.mouseleave));
				currentEventListeners.mouseleave = null;
			}
			if(currentEventListeners.touchstart) {
				canvasElement.removeEventListener("touchstart", /** @type {function(Event)} */ (currentEventListeners.touchstart));
				currentEventListeners.touchstart = null;
			}
			if(currentEventListeners.touchend) {
				canvasElement.removeEventListener("touchend", /** @type {function(Event)} */ (currentEventListeners.touchend));
				currentEventListeners.touchend = null;
			}
			if(currentEventListeners.touchmove) {
				canvasElement.removeEventListener("touchmove", /** @type {function(Event)} */ (currentEventListeners.touchmove));
				currentEventListeners.touchmove = null;
			}
			if(currentEventListeners.touchcancel) {
				canvasElement.removeEventListener("touchcancel", /** @type {function(Event)} */ (currentEventListeners.touchcancel));
				currentEventListeners.touchcancel = null;
			}
			if(currentEventListeners.gamepadconnected) {
				window.removeEventListener("gamepadconnected", /** @type {function(Event)} */ (currentEventListeners.gamepadconnected));
				currentEventListeners.gamepadconnected = null;
			}
			if(currentEventListeners.gamepaddisconnected) {
				window.removeEventListener("gamepaddisconnected", /** @type {function(Event)} */ (currentEventListeners.gamepaddisconnected));
				currentEventListeners.gamepaddisconnected = null;
			}
			if(currentEventListeners.keydown) {
				window.removeEventListener("keydown", /** @type {function(Event)} */ (currentEventListeners.keydown));
				currentEventListeners.keydown = null;
			}
			if(currentEventListeners.keyup) {
				window.removeEventListener("keyup", /** @type {function(Event)} */ (currentEventListeners.keyup));
				currentEventListeners.keyup = null;
			}
			if(currentEventListeners.touchKeyboardOpenZone_touchstart) {
				touchKeyboardOpenZone.removeEventListener("touchstart", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchstart));
				currentEventListeners.touchKeyboardOpenZone_touchstart = null;
			}
			if(currentEventListeners.touchKeyboardOpenZone_touchend) {
				touchKeyboardOpenZone.removeEventListener("touchend", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchend));
				currentEventListeners.touchKeyboardOpenZone_touchend = null;
			}
			if(currentEventListeners.touchKeyboardOpenZone_touchmove) {
				touchKeyboardOpenZone.removeEventListener("touchmove", /** @type {function(Event)} */ (currentEventListeners.touchKeyboardOpenZone_touchmove));
				currentEventListeners.touchKeyboardOpenZone_touchmove = null;
			}
			if(currentEventListeners.wheel) {
				canvasElement.removeEventListener("wheel", /** @type {function(Event)} */ (currentEventListeners.wheel));
				currentEventListeners.wheel = null;
			}
			if(currentEventListeners.focus) {
				window.removeEventListener("focus", /** @type {function(Event)} */ (currentEventListeners.focus));
				currentEventListeners.focus = null;
			}
			if(currentEventListeners.blur) {
				window.removeEventListener("blur", /** @type {function(Event)} */ (currentEventListeners.blur));
				currentEventListeners.blur = null;
			}
			if(currentEventListeners.pointerlock) {
				document.removeEventListener("pointerlockchange", /** @type {function(Event)} */ (currentEventListeners.pointerlock));
				currentEventListeners.pointerlock = null;
			}
			if(currentEventListeners.pointerlockerr) {
				document.removeEventListener("pointerlockerror", /** @type {function(Event)} */ (currentEventListeners.pointerlockerr));
				currentEventListeners.pointerlockerr = null;
			}
			if(currentEventListeners.fullscreenChange) {
				fullscreenQuery.removeEventListener("change", /** @type {function(Event)} */ (currentEventListeners.fullscreenChange));
				currentEventListeners.fullscreenChange = null;
			}
		}catch(ex) {
			eagError("Failed to remove event listeners! {}", ex);
		}
		removeEventHandlers = null;
	};
}

function initNoPlatformInput(inputImports) {
	setUnsupportedFunc(inputImports, platfInputName, "keyboardLayoutSupported");
	setUnsupportedFunc(inputImports, platfInputName, "iterateKeyboardLayout");
	setUnsupportedFunc(inputImports, platfInputName, "updateCanvasSize");
	setUnsupportedFunc(inputImports, platfInputName, "updatePlatformAndSleep");
	setUnsupportedFunc(inputImports, platfInputName, "tcGpuFrameUs");
	setUnsupportedFunc(inputImports, platfInputName, "tcGpuMark");
	setUnsupportedFunc(inputImports, platfInputName, "tcGpuTakePart");
	setUnsupportedFunc(inputImports, platfInputName, "tcGpuTakeFrames");
	// every import the game file needs must exist here too, or the singleplayer worker can't load it
	setUnsupportedFunc(inputImports, platfInputName, "tcPaceTake");
	setUnsupportedFunc(inputImports, platfInputName, "isVSyncSupported");
	setUnsupportedFunc(inputImports, platfInputName, "mouseSetGrabbed");
	setUnsupportedFunc(inputImports, platfInputName, "isMouseGrabSupported");
	setUnsupportedFunc(inputImports, platfInputName, "isMouseGrabbed");
	setUnsupportedFunc(inputImports, platfInputName, "isPointerLocked");
	setUnsupportedFunc(inputImports, platfInputName, "supportsFullscreen");
	setUnsupportedFunc(inputImports, platfInputName, "toggleFullscreen");
	setUnsupportedFunc(inputImports, platfInputName, "isFullscreen");
	setUnsupportedFunc(inputImports, platfInputName, "touchSetOpenKeyboardZone");
	setUnsupportedFunc(inputImports, platfInputName, "touchCloseDeviceKeyboard");
	setUnsupportedFunc(inputImports, platfInputName, "touchIsDeviceKeyboardOpenMAYBE");
	setUnsupportedFunc(inputImports, platfInputName, "gamepadSupported");
	setUnsupportedFunc(inputImports, platfInputName, "isVisualViewport");
}
