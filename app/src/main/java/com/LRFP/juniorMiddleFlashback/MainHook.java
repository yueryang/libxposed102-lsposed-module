package com.LRFP.juniorMiddleFlashback;

import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Hooks the phone process (com.android.phone).
 *
 * <p>When the user rejects a ringing incoming call, the module registers
 * call-forwarding-when-busy to a null number so the caller hears the
 * "number not in service" tone, then disables the forwarding again once the
 * call state returns to idle.</p>
 *
 * <p>Key implementation notes:</p>
 * <ul>
 *   <li>The concrete binder implementation running in the phone process is
 *   {@code com.android.phone.PhoneInterfaceManager} (an {@code ITelephony.Stub}
 *   subclass). Hooking the abstract {@code ITelephony} interface itself never
 *   fires, because interface methods carry no code.</li>
 *   <li>On modern Android the dialer's reject action reaches the phone process
 *   through the telephony ConnectionService
 *   ({@code com.android.services.telephony.TelephonyConnection#onReject}), not
 *   through the {@code ITelephony#endCall} binder, so both entry points are
 *   hooked.</li>
 *   <li>{@code com.android.server.TelephonyRegistry} lives in system_server and
 *   cannot even be loaded inside the phone process, so idle detection is done
 *   by polling the call state on a watchdog thread instead.</li>
 *   <li>The call-forwarding method is resolved dynamically: Android 13+ uses
 *   {@code setCallForwarding(int, CallForwardingInfo, ICallForwardingResultCallback)},
 *   while older releases use the int-based
 *   {@code setCallForwarding(int, int, int, String, int)}.</li>
 * </ul>
 */
public final class MainHook extends XposedModule {
	private static final String TAG = "JuniorMiddleFlashback";
	private static final String PHONE_PACKAGE = "com.android.phone";
	private static final String PHONE_INTERFACE_MANAGER = "com.android.phone.PhoneInterfaceManager";
	private static final String PHONE_GLOBALS = "com.android.phone.PhoneGlobals";
	private static final String TELEPHONY_CONNECTION = "com.android.services.telephony.TelephonyConnection";
	private static final String CALL_FORWARDING_INFO = "android.telephony.CallForwardingInfo";
	private static final String NULL_NUMBER = "0000000000";

	// CallForwardingInfo.REASON_BUSY == TelephonyManager.CALL_FORWARDING_REASON_BUSY
	private static final int CF_REASON_BUSY = 1;
	// TelephonyManager.CALL_FORWARDING_ACTION_DISABLE / _REGISTRATION (int-based API only)
	private static final int CF_ACTION_DISABLE = 0;
	private static final int CF_ACTION_REGISTRATION = 3;

	private static final int STRATEGY_NONE = 0;
	private static final int STRATEGY_FORWARDING_INFO = 1;   // Android 13+
	private static final int STRATEGY_SUB_ID_ARGS = 2;       // Android 8-12
	private static final int STRATEGY_LEGACY_ARGS = 3;       // pre-subId fallback

	private static final long POLL_INTERVAL_MS = 400;
	private static final long DISABLE_DELAY_MS = 3000;
	private static final long WATCHDOG_TIMEOUT_MS = 60_000;
	private static final long RE_REGISTER_GUARD_MS = 5000;

	private volatile ClassLoader phoneClassLoader;
	private volatile Class<?> pimClass;
	private volatile Object phoneInterfaceManager;
	private volatile boolean pimResolutionFailed;

	private volatile XposedInterface.Invoker<?, Method> getCallStateInvoker;
	private volatile XposedInterface.Invoker<?, Method> setCallForwardingInvoker;
	private volatile XposedInterface.CtorInvoker<Object> cfInfoCtorInvoker;
	private volatile int forwardingStrategy = STRATEGY_NONE;

	private volatile boolean forwardingSet;
	private volatile long lastRegistrationTime;
	private volatile int activeSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;

	private final Object watchdogLock = new Object();
	private boolean watchdogRunning;

	@Override
	public void onModuleLoaded(ModuleLoadedParam param) {
		log(Log.INFO, TAG, "Loaded in process " + param.getProcessName()
			+ " with libxposed API " + XposedInterface.LIB_API);
	}

	@Override
	public void onPackageLoaded(PackageLoadedParam param) {
		if (!PHONE_PACKAGE.equals(param.getPackageName())) {
			return;
		}

		log(Log.INFO, TAG, "Hooking " + PHONE_PACKAGE + "...");

		phoneClassLoader = param.getDefaultClassLoader();

		try {
			pimClass = phoneClassLoader.loadClass(PHONE_INTERFACE_MANAGER);
			resolveCallStateGetter();
			resolveForwardingMethod();
		} catch (Throwable throwable) {
			log(Log.ERROR, TAG, "Failed to prepare PhoneInterfaceManager hooks.", throwable);
		}

		int hooked = 0;

		// Primary path on modern Android: the dialer rejects an incoming call
		// through the telephony ConnectionService running in this process.
		hooked += hookRejectMethods(TELEPHONY_CONNECTION, "onReject",
			new Class<?>[0],
			new Class<?>[]{int.class},
			new Class<?>[]{String.class});

		// Legacy/binder path: anything calling ITelephony.endCall* directly.
		if (pimClass != null) {
			hooked += hookRejectMethods(PHONE_INTERFACE_MANAGER, "endCallForSubscriber",
				new Class<?>[]{int.class, String.class},
				new Class<?>[]{int.class});
			hooked += hookRejectMethods(PHONE_INTERFACE_MANAGER, "endCall",
				new Class<?>[0],
				new Class<?>[]{int.class});
		}

		if (hooked == 0) {
			log(Log.ERROR, TAG, "No reject entry point could be hooked.");
			return;
		}

		log(Log.INFO, TAG, "Hooks installed (" + hooked + " reject entry points).");
	}

	private int hookRejectMethods(String className, String methodName, Class<?>[]... signatures) {
		Class<?> targetClass;
		try {
			targetClass = phoneClassLoader.loadClass(className);
		} catch (Throwable t) {
			log(Log.WARN, TAG, "Class not found, skipping: " + className);
			return 0;
		}

		int hooked = 0;
		for (Class<?>[] signature : signatures) {
			Method method = findMethod(targetClass, methodName, signature);
			if (method == null) {
				continue;
			}
			try {
				hook(method)
					.setId("juniorMiddleFlashback." + methodName)
					.intercept(chain -> {
						try {
							onUserReject(extractSubId(chain));
						} catch (Throwable t) {
							log(Log.ERROR, TAG, "Reject handling failed.", t);
						}
						return chain.proceed();
					});
				log(Log.INFO, TAG, "Hooked " + method);
				hooked++;
			} catch (Throwable t) {
				log(Log.ERROR, TAG, "Failed to hook " + method, t);
			}
		}
		return hooked;
	}

	private static int extractSubId(XposedInterface.Chain chain) {
		if (!chain.getArgs().isEmpty() && chain.getArg(0) instanceof Integer) {
			return (Integer) chain.getArg(0);
		}
		return SubscriptionManager.INVALID_SUBSCRIPTION_ID;
	}

	private void resolveCallStateGetter() {
		Method getCallState = findMethod(pimClass, "getCallState");
		if (getCallState == null) {
			log(Log.WARN, TAG, "getCallState not found; reject state checks will be skipped.");
			return;
		}
		try {
			getCallStateInvoker = getInvoker(getCallState)
				.setType(XposedInterface.Invoker.Type.ORIGIN);
		} catch (Throwable t) {
			log(Log.ERROR, TAG, "Failed to create getCallState invoker.", t);
		}
	}

	private void resolveForwardingMethod() {
		// Android 13+: setCallForwarding(int subId, CallForwardingInfo info, ICallForwardingResultCallback cb)
		try {
			Class<?> cfInfoClass = phoneClassLoader.loadClass(CALL_FORWARDING_INFO);
			for (Class<?> current = pimClass; current != null; current = current.getSuperclass()) {
				for (Method method : current.getDeclaredMethods()) {
					if (!"setCallForwarding".equals(method.getName())) {
						continue;
					}
					Class<?>[] params = method.getParameterTypes();
					if (params.length == 3 && params[0] == int.class && cfInfoClass.isAssignableFrom(params[1])) {
						Constructor<?> ctor = cfInfoClass.getDeclaredConstructor(
							boolean.class, int.class, String.class, int.class);
						@SuppressWarnings("unchecked")
						XposedInterface.CtorInvoker<Object> ctorInvoker =
							(XposedInterface.CtorInvoker<Object>) getInvoker(ctor)
								.setType(XposedInterface.Invoker.Type.ORIGIN);
						cfInfoCtorInvoker = ctorInvoker;
						setCallForwardingInvoker = getInvoker(method)
							.setType(XposedInterface.Invoker.Type.ORIGIN);
						forwardingStrategy = STRATEGY_FORWARDING_INFO;
						log(Log.INFO, TAG, "Using CallForwardingInfo-based setCallForwarding.");
						return;
					}
				}
			}
		} catch (Throwable t) {
			log(Log.WARN, TAG, "CallForwardingInfo-based setCallForwarding unavailable.", t);
		}

		// Android 8-12: setCallForwarding(int subId, int action, int cfReason, String number, int timeoutMs)
		Method method = findMethod(pimClass, "setCallForwarding",
			int.class, int.class, int.class, String.class, int.class);
		if (method != null) {
			try {
				setCallForwardingInvoker = getInvoker(method)
					.setType(XposedInterface.Invoker.Type.ORIGIN);
				forwardingStrategy = STRATEGY_SUB_ID_ARGS;
				log(Log.INFO, TAG, "Using int-based setCallForwarding with subId.");
				return;
			} catch (Throwable t) {
				log(Log.ERROR, TAG, "Failed to create setCallForwarding invoker.", t);
			}
		}

		// Legacy: setCallForwarding(int action, int cfReason, String number, int timeoutMs)
		method = findMethod(pimClass, "setCallForwarding",
			int.class, int.class, String.class, int.class);
		if (method != null) {
			try {
				setCallForwardingInvoker = getInvoker(method)
					.setType(XposedInterface.Invoker.Type.ORIGIN);
				forwardingStrategy = STRATEGY_LEGACY_ARGS;
				log(Log.INFO, TAG, "Using legacy setCallForwarding without subId.");
				return;
			} catch (Throwable t) {
				log(Log.ERROR, TAG, "Failed to create legacy setCallForwarding invoker.", t);
			}
		}

		log(Log.ERROR, TAG, "No usable setCallForwarding variant found.");
	}

	/**
	 * The PhoneInterfaceManager instance is held by the phone Application
	 * (PhoneGlobals). It is resolved lazily because the Application does not
	 * exist yet when this hook is installed. The field is looked up by type so
	 * renames across Android versions do not break the lookup.
	 */
	private Object ensurePhoneInterfaceManager() {
		Object pim = phoneInterfaceManager;
		if (pim != null || pimResolutionFailed) {
			return pim;
		}
		synchronized (this) {
			if (phoneInterfaceManager != null || pimResolutionFailed) {
				return phoneInterfaceManager;
			}
			try {
				Class<?> globalsClass = phoneClassLoader.loadClass(PHONE_GLOBALS);
				Object globals = null;
				for (Method m : globalsClass.getDeclaredMethods()) {
					if ("getInstance".equals(m.getName()) && m.getParameterCount() == 0) {
						m.setAccessible(true);
						globals = m.invoke(null);
						break;
					}
				}
				if (globals == null) {
					log(Log.WARN, TAG, "PhoneGlobals instance not available yet.");
					return null;
				}
				for (Class<?> current = globalsClass; current != null; current = current.getSuperclass()) {
					for (Field field : current.getDeclaredFields()) {
						if (pimClass.isAssignableFrom(field.getType())) {
							field.setAccessible(true);
							Object candidate = field.get(globals);
							if (candidate != null) {
								phoneInterfaceManager = candidate;
								log(Log.INFO, TAG, "Resolved PhoneInterfaceManager instance.");
								return candidate;
							}
						}
					}
				}
				pimResolutionFailed = true;
				log(Log.ERROR, TAG, "PhoneInterfaceManager field not found in PhoneGlobals.");
			} catch (Throwable t) {
				pimResolutionFailed = true;
				log(Log.ERROR, TAG, "Failed to resolve PhoneInterfaceManager instance.", t);
			}
			return phoneInterfaceManager;
		}
	}

	private void onUserReject(int subIdHint) {
		if (forwardingStrategy == STRATEGY_NONE) {
			return;
		}

		Object pim = ensurePhoneInterfaceManager();
		if (pim == null) {
			return;
		}

		// Only react when an incoming call is still ringing; hanging up an
		// active or held call must not touch call forwarding.
		XposedInterface.Invoker<?, Method> stateInvoker = getCallStateInvoker;
		if (stateInvoker != null) {
			final int callState;
			try {
				callState = (Integer) stateInvoker.invoke(pim);
			} catch (Throwable t) {
				log(Log.ERROR, TAG, "Failed to read call state.", t);
				return;
			}
			if (callState != TelephonyManager.CALL_STATE_RINGING) {
				return;
			}
		}

		long now = System.currentTimeMillis();
		if (forwardingSet && now - lastRegistrationTime < RE_REGISTER_GUARD_MS) {
			// A single rejection can pass through several hooked entry points.
			return;
		}

		int subId = subIdHint;
		if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
			subId = SubscriptionManager.getDefaultVoiceSubscriptionId();
		}
		if (forwardingStrategy != STRATEGY_LEGACY_ARGS
			&& subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
			log(Log.WARN, TAG, "No valid subscription id; skipping forwarding.");
			return;
		}

		log(Log.INFO, TAG, "Ringing call rejected on subId " + subId
			+ "; forwarding busy calls to " + NULL_NUMBER + ".");

		if (!invokeSetCallForwarding(pim, subId, true, NULL_NUMBER)) {
			return;
		}

		forwardingSet = true;
		lastRegistrationTime = now;
		activeSubId = subId;

		startIdleWatchdog();
	}

	private boolean invokeSetCallForwarding(Object pim, int subId, boolean enable, String number) {
		try {
			switch (forwardingStrategy) {
				case STRATEGY_FORWARDING_INFO: {
					Object info = cfInfoCtorInvoker.newInstance(enable, CF_REASON_BUSY, number, 0);
					setCallForwardingInvoker.invoke(pim, subId, info, null);
					return true;
				}
				case STRATEGY_SUB_ID_ARGS: {
					int action = enable ? CF_ACTION_REGISTRATION : CF_ACTION_DISABLE;
					setCallForwardingInvoker.invoke(pim, subId, action, CF_REASON_BUSY, number, 0);
					return true;
				}
				case STRATEGY_LEGACY_ARGS: {
					int action = enable ? CF_ACTION_REGISTRATION : CF_ACTION_DISABLE;
					setCallForwardingInvoker.invoke(pim, action, CF_REASON_BUSY, number, 0);
					return true;
				}
				default:
					return false;
			}
		} catch (Throwable t) {
			log(Log.ERROR, TAG, "setCallForwarding failed (enable=" + enable + ").", t);
			return false;
		}
	}

	private void startIdleWatchdog() {
		synchronized (watchdogLock) {
			if (watchdogRunning) {
				return;
			}
			watchdogRunning = true;
		}
		Thread thread = new Thread(this::runIdleWatchdog, "JMF-IdleWatchdog");
		thread.setDaemon(true);
		thread.start();
	}

	private void runIdleWatchdog() {
		try {
			long start = System.currentTimeMillis();
			while (forwardingSet) {
				Object pim = phoneInterfaceManager;
				if (pim == null) {
					return;
				}
				boolean idle = true;
				XposedInterface.Invoker<?, Method> stateInvoker = getCallStateInvoker;
				if (stateInvoker != null) {
					try {
						idle = (Integer) stateInvoker.invoke(pim) == TelephonyManager.CALL_STATE_IDLE;
					} catch (Throwable t) {
						log(Log.ERROR, TAG, "Watchdog failed to read call state.", t);
						idle = false;
					}
				}
				long now = System.currentTimeMillis();
				boolean settled = now - lastRegistrationTime >= DISABLE_DELAY_MS;
				boolean timedOut = now - start > WATCHDOG_TIMEOUT_MS;
				if ((idle && settled) || timedOut) {
					if (invokeSetCallForwarding(pim, activeSubId, false, "")) {
						forwardingSet = false;
						log(Log.INFO, TAG, timedOut
							? "Watchdog timeout; busy forwarding force-disabled."
							: "Call idle; busy forwarding disabled.");
						return;
					}
				}
				Thread.sleep(POLL_INTERVAL_MS);
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		} finally {
			synchronized (watchdogLock) {
				watchdogRunning = false;
			}
		}
	}

	private static Method findMethod(Class<?> clazz, String name, Class<?>... params) {
		for (Class<?> current = clazz; current != null; current = current.getSuperclass()) {
			try {
				return current.getDeclaredMethod(name, params);
			} catch (NoSuchMethodException ignored) {
				// Try the superclass.
			}
		}
		return null;
	}
}
