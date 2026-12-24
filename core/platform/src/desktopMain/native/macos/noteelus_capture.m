#import <Foundation/Foundation.h>
#import <AppKit/AppKit.h>
#import <CoreGraphics/CoreGraphics.h>
#import <AVFoundation/AVFoundation.h>
#import <CoreMedia/CoreMedia.h>
#import <CoreVideo/CoreVideo.h>
#import <AudioToolbox/AudioToolbox.h>
#import <Vision/Vision.h>
#import <WebKit/WebKit.h>
#import <Carbon/Carbon.h>
#import <QuartzCore/QuartzCore.h>
#import <CoreText/CoreText.h>
#import <ImageIO/ImageIO.h>
#import <UserNotifications/UserNotifications.h>
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
#import <ScreenCaptureKit/ScreenCaptureKit.h>
#endif
#if __has_include(<ServiceManagement/ServiceManagement.h>)
#import <ServiceManagement/ServiceManagement.h>
#endif
#include <math.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"

typedef void (*ncap_tray_click_cb)(int32_t action);
typedef void (*ncap_void_cb)(void);

static void ncap_write_err(NSError *error, const char *fallback, char *errBuf, int32_t errLen) {
    if (!errBuf || errLen <= 0) return;
    const char *msg = fallback ? fallback : "Native capture error";
    if (error && error.localizedDescription.length > 0) {
        NSString *formatted = [NSString stringWithFormat:@"[%@:%ld] %@", error.domain, (long)error.code, error.localizedDescription];
        if (formatted.UTF8String) msg = formatted.UTF8String;
    }
    strlcpy(errBuf, msg, (size_t)errLen);
}

static void ncap_run_on_main_sync(dispatch_block_t block) {
    if ([NSThread isMainThread]) {
        block();
    } else {
        dispatch_sync(dispatch_get_main_queue(), block);
    }
}

static void ncap_run_on_main_async(dispatch_block_t block) {
    if ([NSThread isMainThread]) {
        block();
    } else {
        dispatch_async(dispatch_get_main_queue(), block);
    }
}

static NSData *ncap_encode_cgimage_png_data(CGImageRef cgImage) {
    if (!cgImage) return nil;
    NSMutableData *png = [NSMutableData data];
    CGImageDestinationRef dst = CGImageDestinationCreateWithData((__bridge CFMutableDataRef)png, CFSTR("public.png"), 1, NULL);
    if (!dst) return nil;
    CGImageDestinationAddImage(dst, cgImage, NULL);
    BOOL finalized = CGImageDestinationFinalize(dst);
    CFRelease(dst);
    if (!finalized || png.length == 0) return nil;
    return png;
}

static BOOL ncap_write_cgimage_png(CGImageRef cgImage, NSString *path, NSError **outErr) {
    if (!cgImage || path.length == 0) return NO;
    NSData *png = ncap_encode_cgimage_png_data(cgImage);
    if (!png) return NO;
    return [png writeToFile:path options:NSDataWritingAtomic error:outErr];
}

// ---- TRAY ICON (NSStatusBar) ----

@interface NcapTrayTarget : NSObject
@property (nonatomic, assign) ncap_tray_click_cb callback;
@property (nonatomic, strong) NSMenu *contextMenu;
@end

static BOOL ncap_compute_tray_anchor_on_main(double *outX, double *outY, double *outW, double *outH);

@implementation NcapTrayTarget
- (void)onStatusClick:(id)sender {
    ncap_compute_tray_anchor_on_main(NULL, NULL, NULL, NULL);
    NSEvent *event = [NSApp currentEvent];
    BOOL isRight = (event.type == NSEventTypeRightMouseUp ||
                    event.type == NSEventTypeRightMouseDown ||
                    ((event.modifierFlags & NSEventModifierFlagControl) != 0));
    if (isRight && self.contextMenu) {
        [self.contextMenu popUpMenuPositioningItem:nil atLocation:NSMakePoint(0, 0) inView:(NSView *)sender];
        return;
    }
    if (self.callback) self.callback(1);
}
- (void)onMenuOpen:(id)sender { if (self.callback) self.callback(2); }
- (void)onMenuSettings:(id)sender { if (self.callback) self.callback(3); }
- (void)onMenuQuit:(id)sender { if (self.callback) self.callback(4); }
@end

static NSStatusItem *gTrayItem = nil;
static NcapTrayTarget *gTrayTarget = nil;
static NSImage *gTrayNormalImage = nil;
static NSImage *gTrayRecImage = nil;

static NSImage *ncap_load_tray_image(const char *pathUtf8, BOOL asTemplate) {
    if (!pathUtf8) return nil;
    NSString *path = [NSString stringWithUTF8String:pathUtf8];
    if (path.length == 0) return nil;
    NSImage *img = [[NSImage alloc] initWithContentsOfFile:path];
    if (!img) return nil;
    NSImageRep *rep = img.representations.firstObject;
    CGFloat w = (rep && rep.pixelsWide > 0) ? rep.pixelsWide / 2.0 : 16.0;
    CGFloat h = (rep && rep.pixelsHigh > 0) ? rep.pixelsHigh / 2.0 : 16.0;
    [img setSize:NSMakeSize(w, h)];
    [img setTemplate:asTemplate];
    return img;
}

int32_t ncap_available(void) {
    return 1;
}

int32_t ncap_has_screen_permission(void) {
    if (@available(macOS 10.15, *)) {
        return CGPreflightScreenCaptureAccess() ? 1 : 0;
    }
    return 1;
}

int32_t ncap_request_screen_permission(void) {
    if (@available(macOS 10.15, *)) {
        return CGRequestScreenCaptureAccess() ? 1 : 0;
    }
    return 1;
}

void ncap_request_camera_permission(void) {
    if (@available(macOS 10.14, *)) {
        AVAuthorizationStatus auth = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeVideo];
        if (auth == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:AVMediaTypeVideo completionHandler:^(BOOL granted) {
                (void)granted;
            }];
        }
    }
}

static void ncap_install_overlay_activation_guard_on_main(void);

int32_t ncap_tray_create(
    const char *iconPngPath,
    const char *recIconPngPath,
    const char *openLabel,
    const char *settingsLabel,
    const char *quitLabel,
    ncap_tray_click_cb cb
) {
    __block int32_t ok = 0;
    NSString *openStr = openLabel ? [NSString stringWithUTF8String:openLabel] : @"Open Noteelus";
    NSString *settingsStr = settingsLabel ? [NSString stringWithUTF8String:settingsLabel] : @"Settings";
    NSString *quitStr = quitLabel ? [NSString stringWithUTF8String:quitLabel] : @"Quit";
    ncap_run_on_main_sync(^{
        if (gTrayItem) {
            [[NSStatusBar systemStatusBar] removeStatusItem:gTrayItem];
            gTrayItem = nil;
        }
        gTrayNormalImage = ncap_load_tray_image(iconPngPath, YES);
        gTrayRecImage = ncap_load_tray_image(recIconPngPath, NO);
        if (!gTrayNormalImage) {
            ok = 0;
            return;
        }
        NSStatusItem *item = [[NSStatusBar systemStatusBar] statusItemWithLength:NSVariableStatusItemLength];
        NcapTrayTarget *target = [NcapTrayTarget new];
        target.callback = cb;

        NSMenu *menu = [[NSMenu alloc] initWithTitle:@"Noteelus"];
        NSMenuItem *mOpen = [[NSMenuItem alloc] initWithTitle:openStr action:@selector(onMenuOpen:) keyEquivalent:@""];
        [mOpen setTarget:target];
        NSMenuItem *mSettings = [[NSMenuItem alloc] initWithTitle:settingsStr action:@selector(onMenuSettings:) keyEquivalent:@""];
        [mSettings setTarget:target];
        NSMenuItem *mQuit = [[NSMenuItem alloc] initWithTitle:quitStr action:@selector(onMenuQuit:) keyEquivalent:@""];
        [mQuit setTarget:target];
        [menu addItem:mOpen];
        [menu addItem:mSettings];
        [menu addItem:[NSMenuItem separatorItem]];
        [menu addItem:mQuit];
        target.contextMenu = menu;

        NSStatusBarButton *btn = item.button;
        if (btn) {
            btn.image = gTrayNormalImage;
            btn.imagePosition = NSImageOnly;
            btn.target = target;
            btn.action = @selector(onStatusClick:);
            [btn sendActionOn:(NSEventMaskLeftMouseUp | NSEventMaskRightMouseUp)];
        }
        gTrayItem = item;
        gTrayTarget = target;
        ncap_install_overlay_activation_guard_on_main();
        ok = 1;
    });
    return ok;
}

void ncap_tray_set_recording(int32_t recording) {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (!gTrayItem || !gTrayItem.button) return;
        gTrayItem.button.image = (recording && gTrayRecImage) ? gTrayRecImage : gTrayNormalImage;
    });
}

static BOOL gHasCachedTrayAnchor = NO;
static double gCachedTrayX = 0.0;
static double gCachedTrayY = 0.0;
static double gCachedTrayW = 0.0;
static double gCachedTrayH = 0.0;

static BOOL ncap_compute_tray_anchor_on_main(double *outX, double *outY, double *outW, double *outH) {
    if (!gTrayItem || !gTrayItem.button || !gTrayItem.button.window) return NO;
    NSWindow *win = gTrayItem.button.window;
    NSRect winRect = [win convertRectToScreen:[gTrayItem.button convertRect:gTrayItem.button.bounds toView:nil]];
    NSPoint mouse = [NSEvent mouseLocation];
    NSScreen *mouseScreen = nil;
    for (NSScreen *screen in [NSScreen screens]) {
        if (NSPointInRect(mouse, screen.frame)) {
            mouseScreen = screen;
            break;
        }
    }
    if (mouseScreen != nil &&
        !NSIntersectsRect(winRect, mouseScreen.frame) &&
        mouse.y >= NSMaxY(mouseScreen.frame) - 64.0) {
        CGFloat barH = fmax(24.0, winRect.size.height);
        CGFloat itemW = fmax(24.0, winRect.size.width);
        winRect = NSMakeRect(mouse.x - itemW * 0.5, NSMaxY(mouseScreen.frame) - barH, itemW, barH);
    }
    NSScreen *primary = [NSScreen screens].firstObject;
    CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
    double rx = winRect.origin.x;
    // Convert Cocoa bottom-left origin to top-left screen coordinates for Compose WindowPosition
    double ry = primaryH - (winRect.origin.y + winRect.size.height);
    double rw = winRect.size.width;
    double rh = winRect.size.height;
    gCachedTrayX = rx;
    gCachedTrayY = ry;
    gCachedTrayW = rw;
    gCachedTrayH = rh;
    gHasCachedTrayAnchor = YES;
    if (outX) *outX = rx;
    if (outY) *outY = ry;
    if (outW) *outW = rw;
    if (outH) *outH = rh;
    return YES;
}

int32_t ncap_tray_get_anchor_rect(double *outX, double *outY, double *outW, double *outH) {
    if ([NSThread isMainThread]) {
        return ncap_compute_tray_anchor_on_main(outX, outY, outW, outH) ? 1 : 0;
    }
    __block int32_t found = 0;
    __block double rx = 0.0, ry = 0.0, rw = 0.0, rh = 0.0;
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    dispatch_async(dispatch_get_main_queue(), ^{
        if (ncap_compute_tray_anchor_on_main(&rx, &ry, &rw, &rh)) {
            found = 1;
        }
        dispatch_semaphore_signal(sem);
    });
    if (dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, (int64_t)(150 * NSEC_PER_MSEC))) == 0) {
        if (found) {
            if (outX) *outX = rx;
            if (outY) *outY = ry;
            if (outW) *outW = rw;
            if (outH) *outH = rh;
            return 1;
        }
        return 0;
    }
    if (gHasCachedTrayAnchor) {
        if (outX) *outX = gCachedTrayX;
        if (outY) *outY = gCachedTrayY;
        if (outW) *outW = gCachedTrayW;
        if (outH) *outH = gCachedTrayH;
        return 1;
    }
    return 0;
}

void ncap_stop_outside_click_monitor(void);

void ncap_tray_destroy(void) {
    ncap_stop_outside_click_monitor();
    ncap_run_on_main_async(^{
        if (gTrayItem) {
            [[NSStatusBar systemStatusBar] removeStatusItem:gTrayItem];
            gTrayItem = nil;
        }
        gTrayTarget = nil;
        gTrayNormalImage = nil;
        gTrayRecImage = nil;
        gHasCachedTrayAnchor = NO;
    });
}

void ncap_set_dock_visible(int32_t visible) {
    ncap_run_on_main_async(^{
        if (!NSApp) return;
        NSApplicationActivationPolicy target = visible
            ? NSApplicationActivationPolicyRegular
            : NSApplicationActivationPolicyAccessory;
        BOOL changed = ([NSApp activationPolicy] != target);
        if (changed) {
            [NSApp setActivationPolicy:target];
        }
        if (visible) {
            dispatch_block_t activateBlock = ^{
                if (@available(macOS 14.0, *)) {
                    [NSApp activate];
                } else {
                    [NSApp activateIgnoringOtherApps:YES];
                }
            };
            activateBlock();
            if (changed) {
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(60 * NSEC_PER_MSEC)), dispatch_get_main_queue(), activateBlock);
            }
        }
    });
}

// ---- CLIPBOARD & FRONTMOST APP ----

int64_t ncap_pasteboard_change_count(void) {
    return (int64_t)[NSPasteboard generalPasteboard].changeCount;
}

int32_t ncap_pasteboard_is_concealed(void) {
    NSPasteboard *pb = [NSPasteboard generalPasteboard];
    NSArray<NSPasteboardType> *types = pb.types;
    if (!types) return 0;
    NSSet<NSString *> *concealed = [NSSet setWithObjects:
        @"org.nspasteboard.ConcealedType",
        @"org.nspasteboard.TransientType",
        @"org.nspasteboard.AutoGeneratedType",
        @"com.agilebits.onepassword",
        @"com.typeit4me.clipping",
        @"PasswordPboardType",
        nil
    ];
    for (NSString *t in types) {
        if ([concealed containsObject:t]) return 1;
    }
    return 0;
}

@interface NcapLazyImagePasteboardProvider : NSObject <NSPasteboardItemDataProvider>
@property (nonatomic, copy) NSData *pngData;
@end

@implementation NcapLazyImagePasteboardProvider
- (void)pasteboard:(NSPasteboard *)pasteboard item:(NSPasteboardItem *)item provideDataForType:(NSPasteboardType)type {
    if ([type isEqualToString:NSPasteboardTypeTIFF] && self.pngData.length > 0) {
        NSImage *img = [[NSImage alloc] initWithData:self.pngData];
        NSData *tiffData = img ? [img TIFFRepresentation] : nil;
        if (tiffData) {
            [item setData:tiffData forType:NSPasteboardTypeTIFF];
        }
    }
}
@end

static NcapLazyImagePasteboardProvider *gLastClipboardProvider = nil;

int32_t ncap_pasteboard_set_png(const void *pngBytes, int32_t len) {
    if (!pngBytes || len <= 0) return 0;
    NSData *pngData = [NSData dataWithBytes:pngBytes length:(NSUInteger)len];
    if (!pngData) return 0;
    __block BOOL ok = NO;
    ncap_run_on_main_sync(^{
        NSPasteboard *pb = [NSPasteboard generalPasteboard];
        [pb clearContents];
        NSPasteboardItem *item = [[NSPasteboardItem alloc] init];
        BOOL wrotePng = [item setData:pngData forType:NSPasteboardTypePNG];
        NcapLazyImagePasteboardProvider *provider = [NcapLazyImagePasteboardProvider new];
        provider.pngData = pngData;
        gLastClipboardProvider = provider;
        [item setDataProvider:provider forTypes:@[NSPasteboardTypeTIFF]];
        ok = wrotePng && [pb writeObjects:@[item]];
    });
    return ok ? 1 : 0;
}

int32_t ncap_frontmost_app_info(char *outName, int32_t nameLen, char *outBundleId, int32_t bundleLen) {
    NSRunningApplication *app = [NSWorkspace sharedWorkspace].frontmostApplication;
    if (!app) return 0;
    if (outName && nameLen > 0) {
        const char *u = app.localizedName.UTF8String ?: "";
        strlcpy(outName, u, (size_t)nameLen);
    }
    if (outBundleId && bundleLen > 0) {
        const char *u = app.bundleIdentifier.UTF8String ?: "";
        strlcpy(outBundleId, u, (size_t)bundleLen);
    }
    return 1;
}

// ---- BACKGROUND CAPTURE & OVERLAY WINDOW CONFIGURATION ----

static NSMutableArray<NSWindow *> *gHiddenMainWindows = nil;
static pid_t gPrevFrontAppPid = 0;
static uint64_t gBgSessionGen = 0;
static BOOL gBgSessionActive = NO;
static BOOL gAutoSuppressedMainOnOverlayClick = NO;
static BOOL gRestoreHiddenMainOnResign = NO;
static CFAbsoluteTime gExplicitMainOpenUntil = 0.0;

static BOOL ncap_is_capture_window_title(NSString *title) {
    if (title.length == 0) return NO;
    if ([title hasPrefix:@"Noteelus Sélection"]) return YES;
    static NSSet<NSString *> *captureTitles = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        captureTitles = [NSSet setWithObjects:
            @"Noteelus Tray",
            @"Noteelus Sélection",
            @"Noteelus OCR Progress",
            @"Aperçu capture",
            @"Noteelus Toast",
            @"Enregistrement Noteelus",
            @"Noteelus Compte à rebours",
            @"Capture texte Noteelus",
            @"Noteelus Presse-papiers",
            @"Éditer la vidéo",
            @"Annoter la capture",
            @"Aperçu presse-papiers",
            @"Aperçu presse-papiers étendu",
            @"Noteelus Webclip",
            @"Noteelus Scroll Capture",
            @"Noteelus Scroll Border",
            @"Noteelus Agenda Reminder",
            @"Noteelus MCP Activity",
            @"Noteelus Quick-Fill",
            @"Noteelus Camera Preview",
            nil
        ];
    });
    return [captureTitles containsObject:title];
}

static NSSet<NSNumber *> *ncap_collect_capture_overlay_window_numbers_on_main(NSString *extraDismissTitle) {
    NSMutableSet<NSNumber *> *nums = [NSMutableSet set];
    for (NSWindow *win in [NSApp windows]) {
        NSInteger wn = win.windowNumber;
        if (wn <= 0) continue;
        if (ncap_is_capture_window_title(win.title) ||
            (extraDismissTitle.length > 0 && [win.title isEqualToString:extraDismissTitle])) {
            [nums addObject:@((uint32_t)wn)];
        }
    }
    return nums;
}

int32_t ncap_is_app_frontmost(void) {
    NSRunningApplication *front = [NSWorkspace sharedWorkspace].frontmostApplication;
    if (!front) return 1;
    return (front.processIdentifier == getpid()) ? 1 : 0;
}

void ncap_remember_prev_front_app(void) {
    NSRunningApplication *front = [NSWorkspace sharedWorkspace].frontmostApplication;
    if (front && front.processIdentifier != getpid()) {
        gPrevFrontAppPid = front.processIdentifier;
    }
}

static BOOL ncap_is_capture_overlay_window(NSWindow *win) {
    if (!win) return NO;
    if (ncap_is_capture_window_title(win.title)) return YES;
    if (win.parentWindow != nil && ncap_is_capture_window_title(win.parentWindow.title)) return YES;
    if (win.sheetParent != nil && ncap_is_capture_window_title(win.sheetParent.title)) return YES;
    return NO;
}

static void ncap_hide_visible_main_windows_on_main(void) {
    if (!gHiddenMainWindows) {
        gHiddenMainWindows = [NSMutableArray array];
    }
    for (NSWindow *win in [NSApp windows]) {
        if (!win.isVisible || win.isMiniaturized) continue;
        NSString *cls = NSStringFromClass([win class]);
        if (![cls containsString:@"AWTWindow"]) continue;
        if (ncap_is_capture_overlay_window(win)) continue;
        if (win.title.length == 0 && win.level > NSNormalWindowLevel) continue;
        if (![gHiddenMainWindows containsObject:win]) {
            [gHiddenMainWindows addObject:win];
        }
        [win orderOut:nil];
    }
}

static void ncap_restore_hidden_main_windows_on_main(void) {
    if (!gHiddenMainWindows) return;
    NSArray<NSWindow *> *toRestore = [gHiddenMainWindows copy];
    [gHiddenMainWindows removeAllObjects];
    for (NSWindow *win in toRestore) {
        if (!win.isVisible && !win.isMiniaturized) {
            [win orderBack:nil];
        }
    }
}

static void ncap_install_overlay_activation_guard_on_main(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        NSNotificationCenter *nc = [NSNotificationCenter defaultCenter];
        [nc addObserverForName:NSApplicationWillBecomeActiveNotification
                        object:NSApp
                         queue:[NSOperationQueue mainQueue]
                    usingBlock:^(__unused NSNotification *note) {
            if (CFAbsoluteTimeGetCurrent() < gExplicitMainOpenUntil) {
                gRestoreHiddenMainOnResign = NO;
                return;
            }
            if (gBgSessionActive) {
                ncap_hide_visible_main_windows_on_main();
                return;
            }
            BOOL isClickOnOverlay = NO;
            NSEvent *curEv = [NSApp currentEvent];
            if (curEv != nil) {
                NSEventType t = curEv.type;
                if ((t == NSEventTypeLeftMouseDown ||
                     t == NSEventTypeRightMouseDown ||
                     t == NSEventTypeOtherMouseDown ||
                     t == NSEventTypeLeftMouseUp) &&
                    curEv.window != nil &&
                    ncap_is_capture_overlay_window(curEv.window)) {
                    isClickOnOverlay = YES;
                }
            } else if ([NSEvent pressedMouseButtons] != 0) {
                NSPoint mouse = [NSEvent mouseLocation];
                for (NSWindow *win in [NSApp windows]) {
                    if (win.isVisible &&
                        ncap_is_capture_overlay_window(win) &&
                        NSPointInRect(mouse, win.frame)) {
                        isClickOnOverlay = YES;
                        break;
                    }
                }
            }
            if (isClickOnOverlay) {
                ncap_remember_prev_front_app();
                ncap_hide_visible_main_windows_on_main();
                if (gHiddenMainWindows.count > 0) {
                    gAutoSuppressedMainOnOverlayClick = YES;
                }
            } else if (gAutoSuppressedMainOnOverlayClick || gRestoreHiddenMainOnResign) {
                gAutoSuppressedMainOnOverlayClick = NO;
                gRestoreHiddenMainOnResign = NO;
                ncap_restore_hidden_main_windows_on_main();
            }
        }];

        [nc addObserverForName:NSApplicationDidResignActiveNotification
                        object:NSApp
                         queue:[NSOperationQueue mainQueue]
                    usingBlock:^(__unused NSNotification *note) {
            if (!gBgSessionActive && (gAutoSuppressedMainOnOverlayClick || gRestoreHiddenMainOnResign)) {
                gAutoSuppressedMainOnOverlayClick = NO;
                gRestoreHiddenMainOnResign = NO;
                ncap_restore_hidden_main_windows_on_main();
            }
        }];
    });
}

void ncap_begin_background_capture(void) {
    ncap_run_on_main_async(^{
        ncap_install_overlay_activation_guard_on_main();
        gBgSessionGen++;
        gBgSessionActive = YES;
        gAutoSuppressedMainOnOverlayClick = NO;
        gRestoreHiddenMainOnResign = NO;
        ncap_hide_visible_main_windows_on_main();
    });
}

static void ncap_activate_prev_app_on_main(NSRunningApplication *prevApp) {
    if (!prevApp) return;
    if (@available(macOS 14.0, *)) {
#if defined(MAC_OS_VERSION_14_0) && MAC_OS_X_VERSION_MAX_ALLOWED >= MAC_OS_VERSION_14_0
        [NSApp yieldActivationToApplication:prevApp];
#endif
        [prevApp activateWithOptions:0];
    } else {
        [prevApp activateWithOptions:NSApplicationActivateIgnoringOtherApps];
    }
}

void ncap_reactivate_prev_front_app(void) {
    ncap_run_on_main_async(^{
        if (gPrevFrontAppPid > 0 && gPrevFrontAppPid != getpid()) {
            NSRunningApplication *curFront = [NSWorkspace sharedWorkspace].frontmostApplication;
            if (curFront && curFront.processIdentifier == getpid()) {
                NSRunningApplication *prevApp = [NSRunningApplication runningApplicationWithProcessIdentifier:gPrevFrontAppPid];
                ncap_activate_prev_app_on_main(prevApp);
            }
        }
    });
}

void ncap_end_background_capture(int32_t restorePrevApp) {
    ncap_run_on_main_async(^{
        uint64_t gen = ++gBgSessionGen;
        gBgSessionActive = NO;
        gAutoSuppressedMainOnOverlayClick = NO;
        gRestoreHiddenMainOnResign = NO;
        if (restorePrevApp == 0) {
            gExplicitMainOpenUntil = CFAbsoluteTimeGetCurrent() + 0.6;
            ncap_restore_hidden_main_windows_on_main();
            return;
        }
        if (restorePrevApp == 2) {
            NSRunningApplication *curFront = [NSWorkspace sharedWorkspace].frontmostApplication;
            BOOL isFrontmost = [NSApp isActive] || (curFront && curFront.processIdentifier == getpid());
            if (isFrontmost && gHiddenMainWindows.count > 0) {
                gRestoreHiddenMainOnResign = YES;
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(1200 * NSEC_PER_MSEC)), dispatch_get_main_queue(), ^{
                    if (gBgSessionGen == gen && !gBgSessionActive && gRestoreHiddenMainOnResign) {
                        NSRunningApplication *stillFront = [NSWorkspace sharedWorkspace].frontmostApplication;
                        BOOL stillActive = [NSApp isActive] || (stillFront && stillFront.processIdentifier == getpid());
                        if (stillActive && gPrevFrontAppPid > 0 && gPrevFrontAppPid != getpid()) {
                            NSRunningApplication *prevApp = [NSRunningApplication runningApplicationWithProcessIdentifier:gPrevFrontAppPid];
                            ncap_activate_prev_app_on_main(prevApp);
                            dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(150 * NSEC_PER_MSEC)), dispatch_get_main_queue(), ^{
                                if (gBgSessionGen == gen && !gBgSessionActive && !gAutoSuppressedMainOnOverlayClick && gRestoreHiddenMainOnResign) {
                                    gRestoreHiddenMainOnResign = NO;
                                    ncap_restore_hidden_main_windows_on_main();
                                }
                            });
                        } else {
                            gRestoreHiddenMainOnResign = NO;
                            ncap_restore_hidden_main_windows_on_main();
                        }
                    }
                });
                return;
            }
            ncap_restore_hidden_main_windows_on_main();
            return;
        }
        if (gPrevFrontAppPid > 0 && gPrevFrontAppPid != getpid()) {
            NSRunningApplication *curFront = [NSWorkspace sharedWorkspace].frontmostApplication;
            if (curFront && curFront.processIdentifier == getpid()) {
                NSRunningApplication *prevApp = [NSRunningApplication runningApplicationWithProcessIdentifier:gPrevFrontAppPid];
                ncap_activate_prev_app_on_main(prevApp);
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(80 * NSEC_PER_MSEC)), dispatch_get_main_queue(), ^{
                    if (gBgSessionGen == gen && !gBgSessionActive && !gAutoSuppressedMainOnOverlayClick && !gRestoreHiddenMainOnResign) {
                        ncap_restore_hidden_main_windows_on_main();
                    }
                });
                return;
            }
        }
        ncap_restore_hidden_main_windows_on_main();
    });
}

static id gOutsideGlobalMon = nil;
static id gOutsideLocalMon = nil;
static ncap_void_cb gOutsideClickCb = NULL;
static NSString *gOutsideOwnerTitle = nil;

void ncap_stop_outside_click_monitor(void) {
    ncap_run_on_main_async(^{
        if (gOutsideGlobalMon) {
            [NSEvent removeMonitor:gOutsideGlobalMon];
            gOutsideGlobalMon = nil;
        }
        if (gOutsideLocalMon) {
            [NSEvent removeMonitor:gOutsideLocalMon];
            gOutsideLocalMon = nil;
        }
        gOutsideClickCb = NULL;
        gOutsideOwnerTitle = nil;
    });
}

void ncap_start_outside_click_monitor(const char *ownerTitleUtf8, ncap_void_cb cb) {
    NSString *ownerTitle = ownerTitleUtf8 ? [NSString stringWithUTF8String:ownerTitleUtf8] : nil;
    ncap_run_on_main_async(^{
        if (gOutsideGlobalMon) {
            [NSEvent removeMonitor:gOutsideGlobalMon];
            gOutsideGlobalMon = nil;
        }
        if (gOutsideLocalMon) {
            [NSEvent removeMonitor:gOutsideLocalMon];
            gOutsideLocalMon = nil;
        }
        gOutsideClickCb = NULL;
        gOutsideOwnerTitle = nil;
        if (!cb || ownerTitle.length == 0) return;
        gOutsideOwnerTitle = ownerTitle;
        gOutsideClickCb = cb;

        NSEventMask mask = NSEventMaskLeftMouseDown | NSEventMaskRightMouseDown | NSEventMaskOtherMouseDown;
        gOutsideGlobalMon = [NSEvent addGlobalMonitorForEventsMatchingMask:mask handler:^(__unused NSEvent *ev) {
            NSPoint mouse = [NSEvent mouseLocation];
            if (gTrayItem && gTrayItem.button && gTrayItem.button.window &&
                NSPointInRect(mouse, gTrayItem.button.window.frame)) {
                return;
            }
            NSString *owner = gOutsideOwnerTitle;
            for (NSWindow *win in [NSApp windows]) {
                if (!win.isVisible) continue;
                if ((owner && [win.title isEqualToString:owner]) ||
                    [win.title isEqualToString:@"Aperçu presse-papiers"]) {
                    if (NSPointInRect(mouse, win.frame)) {
                        return;
                    }
                }
            }
            ncap_void_cb fn = gOutsideClickCb;
            if (fn) fn();
        }];

        gOutsideLocalMon = [NSEvent addLocalMonitorForEventsMatchingMask:mask handler:^NSEvent *(NSEvent *ev) {
            NSWindow *clickedWin = ev.window;
            if (clickedWin != nil) {
                if (gTrayItem && gTrayItem.button && clickedWin == gTrayItem.button.window) {
                    return ev;
                }
                NSString *owner = gOutsideOwnerTitle;
                if ((owner && [clickedWin.title isEqualToString:owner]) ||
                    [clickedWin.title isEqualToString:@"Aperçu presse-papiers"]) {
                    return ev;
                }
                if (clickedWin.parentWindow != nil && owner &&
                    [clickedWin.parentWindow.title isEqualToString:owner]) {
                    return ev;
                }
                if (clickedWin.title.length == 0) {
                    return ev;
                }
                ncap_void_cb fn = gOutsideClickCb;
                if (fn) fn();
            }
            return ev;
        }];
    });
}

static NSObject *ncap_sc_cache_lock(void) {
    static NSObject *lock = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        lock = [NSObject new];
    });
    return lock;
}

static NSMutableSet<NSNumber *> *gScrollOverlayWinNums = nil;
static void ncap_sc_invalidate_display_cache(void);
static BOOL ncap_has_active_or_pending_selector_on_main(void);
static void ncap_refresh_active_recorders_for_overlay_on_main(void);

static void ncap_ensure_scroll_overlay_close_observer_on_main(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        [[NSNotificationCenter defaultCenter]
            addObserverForName:NSWindowWillCloseNotification
                        object:nil
                         queue:[NSOperationQueue mainQueue]
                    usingBlock:^(NSNotification *note) {
            NSWindow *win = [note.object isKindOfClass:[NSWindow class]] ? (NSWindow *)note.object : nil;
            if (!win) return;
            if (![win.title isEqualToString:@"Noteelus Scroll Border"] &&
                ![win.title isEqualToString:@"Noteelus Scroll Capture"]) {
                return;
            }
            NSInteger wn = win.windowNumber;
            if (wn <= 0) return;
            BOOL removed = NO;
            @synchronized(ncap_sc_cache_lock()) {
                if (gScrollOverlayWinNums && [gScrollOverlayWinNums containsObject:@((uint32_t)wn)]) {
                    [gScrollOverlayWinNums removeObject:@((uint32_t)wn)];
                    removed = YES;
                }
            }
            if (removed) {
                ncap_sc_invalidate_display_cache();
            }
        }];
    });
}

static NSInteger ncap_screen_overlay_window_level(void) {
    return (NSInteger)CGWindowLevelForKey(kCGAssistiveTechHighWindowLevelKey);
}

void ncap_configure_overlay_window(const char *windowTitleUtf8, int32_t levelKind) {
    if (!windowTitleUtf8) return;
    NSString *target = [NSString stringWithUTF8String:windowTitleUtf8];
    if (target.length == 0) return;
    ncap_run_on_main_async(^{
        ncap_install_overlay_activation_guard_on_main();
        BOOL isModalChild = (levelKind == 2);
        NSInteger targetLevel = isModalChild
            ? NSNormalWindowLevel
            : ((levelKind == 1) ? ncap_screen_overlay_window_level() : NSStatusWindowLevel);
        NSWindowCollectionBehavior behavior =
            NSWindowCollectionBehaviorCanJoinAllSpaces |
            NSWindowCollectionBehaviorFullScreenAuxiliary |
            NSWindowCollectionBehaviorTransient;
        BOOL isScrollBorder = [target isEqualToString:@"Noteelus Scroll Border"];
        BOOL isScrollCapture = [target isEqualToString:@"Noteelus Scroll Capture"];
        BOOL isScrollOverlay = isScrollBorder || isScrollCapture;
        BOOL isRecorderBar = [target isEqualToString:@"Enregistrement Noteelus"];
        BOOL isCountdown = [target isEqualToString:@"Noteelus Compte à rebours"];
        BOOL selectorActive = ncap_has_active_or_pending_selector_on_main();
        BOOL addedScrollWin = NO;
        NSMutableSet<NSNumber *> *visibleScrollNums = [NSMutableSet set];

        if (isScrollOverlay) {
            ncap_ensure_scroll_overlay_close_observer_on_main();
        }

        for (NSWindow *win in [NSApp windows]) {
            BOOL match = [win.title isEqualToString:target];
            if (win.isVisible && win.windowNumber > 0 &&
                ([win.title isEqualToString:@"Noteelus Scroll Border"] ||
                 [win.title isEqualToString:@"Noteelus Scroll Capture"])) {
                [visibleScrollNums addObject:@((uint32_t)win.windowNumber)];
            }
            if (!match) continue;
            win.collectionBehavior = behavior;
            win.hidesOnDeactivate = NO;
            win.acceptsMouseMovedEvents = YES;
            win.level = targetLevel;
            if (levelKind == 0) {
                win.animationBehavior = NSWindowAnimationBehaviorNone;
                win.hasShadow = NO;
            }
            if (isScrollBorder) {
                win.hasShadow = NO;
                win.ignoresMouseEvents = YES;
                win.sharingType = NSWindowSharingNone;
            } else if (isScrollCapture || isRecorderBar || isCountdown) {
                win.sharingType = NSWindowSharingNone;
            }
            if (isScrollOverlay && win.windowNumber > 0) {
                [visibleScrollNums addObject:@((uint32_t)win.windowNumber)];
            }
            if (!isModalChild && win.isVisible && (!selectorActive || isScrollOverlay || levelKind == 1)) {
                [win orderFrontRegardless];
            }
        }

        if (isScrollOverlay) {
            @synchronized(ncap_sc_cache_lock()) {
                if (!gScrollOverlayWinNums) {
                    gScrollOverlayWinNums = [NSMutableSet set];
                }
                for (NSNumber *wn in visibleScrollNums) {
                    if (![gScrollOverlayWinNums containsObject:wn]) {
                        [gScrollOverlayWinNums addObject:wn];
                        addedScrollWin = YES;
                    }
                }
                [gScrollOverlayWinNums intersectSet:visibleScrollNums];
            }
            if (addedScrollWin) {
                ncap_sc_invalidate_display_cache();
            }
        }

        if (isRecorderBar || isCountdown) {
            ncap_refresh_active_recorders_for_overlay_on_main();
        }
    });
}

void ncap_configure_screen_overlay_window(const char *windowTitleUtf8, double x, double y, double w, double h) {
    if (!windowTitleUtf8) return;
    NSString *target = [NSString stringWithUTF8String:windowTitleUtf8];
    if (target.length == 0) return;
    ncap_run_on_main_async(^{
        ncap_install_overlay_activation_guard_on_main();
        NSWindowCollectionBehavior behavior =
            NSWindowCollectionBehaviorCanJoinAllSpaces |
            NSWindowCollectionBehaviorFullScreenAuxiliary |
            NSWindowCollectionBehaviorTransient;
        NSScreen *primary = [NSScreen screens].firstObject;
        CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
        NSRect exactFrame = NSMakeRect(x, primaryH - (y + h), fmax(1.0, w), fmax(1.0, h));
        NSInteger overlayLevel = ncap_screen_overlay_window_level();
        for (NSWindow *win in [NSApp windows]) {
            if ([win.title isEqualToString:target]) {
                win.collectionBehavior = behavior;
                win.hidesOnDeactivate = NO;
                win.level = overlayLevel;
                [win setFrame:exactFrame display:YES];
                [win orderFrontRegardless];
            }
        }
    });
}

// ---- WINDOW LIST & SCREENSHOTS ----

int32_t ncap_list_windows(char *outJson, int32_t outCap) {
    if (!outJson || outCap <= 2) return 0;
    CFArrayRef list = CGWindowListCopyWindowInfo(
        kCGWindowListOptionOnScreenOnly | kCGWindowListExcludeDesktopElements,
        kCGNullWindowID
    );
    if (!list) {
        strlcpy(outJson, "[]", (size_t)outCap);
        return 1;
    }
    pid_t selfPid = [NSProcessInfo processInfo].processIdentifier;
    NSArray *arr = (__bridge_transfer NSArray *)list;
    size_t maxPayload = (size_t)outCap - 1;
    size_t pos = 0;
    size_t count = 0;
    outJson[pos++] = '[';
    for (NSDictionary *info in arr) {
        NSInteger layer = [info[(id)kCGWindowLayer] integerValue];
        if (layer != 0) continue;
        pid_t ownerPid = [info[(id)kCGWindowOwnerPID] intValue];
        if (ownerPid == selfPid) continue;
        NSDictionary *boundsDict = info[(id)kCGWindowBounds];
        CGRect rect = CGRectZero;
        if (!CGRectMakeWithDictionaryRepresentation((__bridge CFDictionaryRef)boundsDict, &rect)) continue;
        if (rect.size.width < 40 || rect.size.height < 40) continue;
        NSNumber *wid = info[(id)kCGWindowNumber];
        NSString *owner = info[(id)kCGWindowOwnerName] ?: @"";
        NSString *name = info[(id)kCGWindowName] ?: @"";
        NSDictionary *entry = @{
            @"id": wid ?: @0,
            @"owner": owner,
            @"title": name,
            @"x": @((int)llround(rect.origin.x)),
            @"y": @((int)llround(rect.origin.y)),
            @"w": @((int)llround(rect.size.width)),
            @"h": @((int)llround(rect.size.height)),
        };
        NSData *entryData = [NSJSONSerialization dataWithJSONObject:entry options:0 error:nil];
        if (!entryData || entryData.length == 0) continue;
        size_t sepLen = (count > 0) ? 1 : 0;
        if (pos + sepLen + entryData.length + 1 > maxPayload) {
            break;
        }
        if (sepLen > 0) {
            outJson[pos++] = ',';
        }
        memcpy(outJson + pos, entryData.bytes, entryData.length);
        pos += entryData.length;
        count++;
    }
    outJson[pos++] = ']';
    outJson[pos] = '\0';
    return 1;
}

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)

@interface NcapSyncCaptureBox : NSObject
@property (nonatomic, assign) BOOL cancelled;
@property (nonatomic, assign) CGImageRef image;
@property (nonatomic, strong) id content;
@property (nonatomic, strong) NSError *error;
@end

@implementation NcapSyncCaptureBox
- (void)dealloc {
    if (_image) {
        CGImageRelease(_image);
        _image = NULL;
    }
}
@end

static NSArray *gCachedScDisplays = nil;
static NSArray *gCachedScWindows = nil;
static CFAbsoluteTime gCachedScDisplaysAt = 0.0;

static void ncap_sc_invalidate_display_cache(void) {
    @synchronized(ncap_sc_cache_lock()) {
        gCachedScDisplays = nil;
        gCachedScWindows = nil;
        gCachedScDisplaysAt = 0.0;
    }
}

static BOOL ncap_sck_screenshot_available(void) {
    if (@available(macOS 14.0, *)) {
        return NSClassFromString(@"SCScreenshotManager") != nil &&
               NSClassFromString(@"SCShareableContent") != nil;
    }
    return NO;
}

API_AVAILABLE(macos(14.0))
static SCShareableContent *ncap_sck_fetch_content_sync(double timeoutSec, NSError **outErr) {
    if ([NSThread isMainThread]) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-20
                                      userInfo:@{NSLocalizedDescriptionKey: @"Synchronous screen capture must not run on the main thread"}];
        }
        return nil;
    }
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    NcapSyncCaptureBox *box = [NcapSyncCaptureBox new];
    [SCShareableContent getShareableContentExcludingDesktopWindows:NO
                                               onScreenWindowsOnly:YES
                                                 completionHandler:^(SCShareableContent *sc, NSError *err) {
        @synchronized(box) {
            if (!box.cancelled) {
                box.content = sc;
                box.error = err;
            }
        }
        dispatch_semaphore_signal(sem);
    }];
    int64_t waitNs = (int64_t)(fmax(0.25, timeoutSec) * (double)NSEC_PER_SEC);
    long timedOut = dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, waitNs));
    SCShareableContent *result = nil;
    NSError *capErr = nil;
    @synchronized(box) {
        if (timedOut != 0) {
            box.cancelled = YES;
            box.content = nil;
            box.error = nil;
        } else {
            result = box.content;
            capErr = box.error;
        }
    }
    if (timedOut != 0) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-21
                                      userInfo:@{NSLocalizedDescriptionKey: @"ScreenCaptureKit content enumeration timed out"}];
        }
        return nil;
    }
    if (result && result.displays.count > 0) {
        @synchronized(ncap_sc_cache_lock()) {
            gCachedScDisplays = [result.displays copy];
            gCachedScWindows = [result.windows copy];
            gCachedScDisplaysAt = CFAbsoluteTimeGetCurrent();
        }
    }
    if (outErr && capErr) *outErr = capErr;
    return result;
}

API_AVAILABLE(macos(14.0))
static CGImageRef ncap_sck_capture_filter_sync(
    SCContentFilter *filter,
    SCStreamConfiguration *cfg,
    double timeoutSec,
    NSError **outErr
) {
    if (!filter || !cfg) return NULL;
    if ([NSThread isMainThread]) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-20
                                      userInfo:@{NSLocalizedDescriptionKey: @"Synchronous screen capture must not run on the main thread"}];
        }
        return NULL;
    }
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    NcapSyncCaptureBox *box = [NcapSyncCaptureBox new];
    [SCScreenshotManager captureImageWithFilter:filter
                                  configuration:cfg
                              completionHandler:^(CGImageRef image, NSError *err) {
        @synchronized(box) {
            if (!box.cancelled) {
                if (image) box.image = CGImageRetain(image);
                box.error = err;
            }
        }
        dispatch_semaphore_signal(sem);
    }];
    int64_t waitNs = (int64_t)(fmax(0.25, timeoutSec) * (double)NSEC_PER_SEC);
    long timedOut = dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, waitNs));
    CGImageRef outImg = NULL;
    NSError *capErr = nil;
    @synchronized(box) {
        if (timedOut != 0) {
            box.cancelled = YES;
            if (box.image) {
                CGImageRelease(box.image);
                box.image = NULL;
            }
            box.error = nil;
        } else {
            outImg = box.image;
            box.image = NULL;
            capErr = box.error;
        }
    }
    if (timedOut != 0) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-22
                                      userInfo:@{NSLocalizedDescriptionKey: @"ScreenCaptureKit screenshot timed out"}];
        }
        return NULL;
    }
    if (outErr && capErr) *outErr = capErr;
    return outImg;
}

#endif

static CGImageRef ncap_capture_window_cgimage_sync(uint32_t windowId, NSError **outErr) {
    if (windowId == 0) return NULL;
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (ncap_sck_screenshot_available()) {
        if (@available(macOS 14.0, *)) {
            NSError *scErr = nil;
            SCShareableContent *sc = ncap_sck_fetch_content_sync(3.0, &scErr);
            if (!sc) {
                if (outErr) *outErr = scErr;
                return NULL;
            }
            SCWindow *target = nil;
            for (SCWindow *win in sc.windows) {
                if (win.windowID == (CGWindowID)windowId) {
                    target = win;
                    break;
                }
            }
            if (!target) {
                if (outErr) {
                    *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                                  code:-23
                                              userInfo:@{NSLocalizedDescriptionKey: @"Target window not found"}];
                }
                return NULL;
            }
            SCContentFilter *filter = [[SCContentFilter alloc] initWithDesktopIndependentWindow:target];
            if (!filter) return NULL;
            CGRect frame = filter.contentRect;
            if (frame.size.width < 1.0 || frame.size.height < 1.0) {
                frame = target.frame;
            }
            double scale = (filter.pointPixelScale > 0.f) ? (double)filter.pointPixelScale : 2.0;
            SCStreamConfiguration *cfg = [SCStreamConfiguration new];
            cfg.width = (size_t)fmax(1.0, llround(frame.size.width * scale));
            cfg.height = (size_t)fmax(1.0, llround(frame.size.height * scale));
            cfg.showsCursor = NO;
            cfg.ignoreShadowsSingleWindow = YES;
            cfg.preservesAspectRatio = YES;
            cfg.captureResolution = SCCaptureResolutionBest;
            return ncap_sck_capture_filter_sync(filter, cfg, 3.0, outErr);
        }
    }
#endif
    return CGWindowListCreateImage(
        CGRectNull,
        kCGWindowListOptionIncludingWindow,
        (CGWindowID)windowId,
        kCGWindowImageBoundsIgnoreFraming | kCGWindowImageBestResolution
    );
}

static CGImageRef ncap_capture_rect_cgimage_sync(
    CGRect globalCgRect,
    BOOL bestResolution,
    NSSet<NSNumber *> *excludedWindowNumbers,
    BOOL allowDisplayCache,
    NSError **outErr
) {
    CGRect reqRect = CGRectMake(
        globalCgRect.origin.x,
        globalCgRect.origin.y,
        fmax(1.0, globalCgRect.size.width),
        fmax(1.0, globalCgRect.size.height)
    );
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (ncap_sck_screenshot_available()) {
        if (@available(macOS 14.0, *)) {
            for (int attempt = 0; attempt < 2; attempt++) {
                NSArray<SCDisplay *> *displays = nil;
                NSArray<SCWindow *> *allWindows = nil;
                BOOL usedCache = NO;

                if (attempt == 0 && allowDisplayCache) {
                    @synchronized(ncap_sc_cache_lock()) {
                        if (gCachedScDisplays.count > 0 &&
                            (CFAbsoluteTimeGetCurrent() - gCachedScDisplaysAt) < 1.5) {
                            if (excludedWindowNumbers.count == 0) {
                                displays = gCachedScDisplays;
                                usedCache = YES;
                            } else if (gCachedScWindows.count > 0) {
                                NSMutableSet<NSNumber *> *cachedIds = [NSMutableSet setWithCapacity:gCachedScWindows.count];
                                for (SCWindow *w in gCachedScWindows) {
                                    [cachedIds addObject:@(w.windowID)];
                                }
                                BOOL allFound = YES;
                                for (NSNumber *exId in excludedWindowNumbers) {
                                    if (![cachedIds containsObject:exId]) {
                                        allFound = NO;
                                        break;
                                    }
                                }
                                if (allFound) {
                                    displays = gCachedScDisplays;
                                    allWindows = gCachedScWindows;
                                    usedCache = YES;
                                }
                            }
                        }
                    }
                }
                if (!displays) {
                    NSError *scErr = nil;
                    SCShareableContent *sc = ncap_sck_fetch_content_sync(3.0, &scErr);
                    if (!sc || sc.displays.count == 0) {
                        if (outErr && scErr) *outErr = scErr;
                        return NULL;
                    }
                    displays = sc.displays;
                    allWindows = sc.windows;
                }

                SCDisplay *picked = nil;
                double bestArea = -1.0;
                for (SCDisplay *disp in displays) {
                    CGRect inter = CGRectIntersection(disp.frame, reqRect);
                    if (!CGRectIsEmpty(inter)) {
                        double area = (double)inter.size.width * (double)inter.size.height;
                        if (area > bestArea) {
                            bestArea = area;
                            picked = disp;
                        }
                    }
                }
                if (!picked) picked = displays.firstObject;
                if (!picked) return NULL;

                CGRect rel = CGRectMake(
                    reqRect.origin.x - picked.frame.origin.x,
                    reqRect.origin.y - picked.frame.origin.y,
                    reqRect.size.width,
                    reqRect.size.height
                );
                CGRect dispBounds = CGRectMake(0.0, 0.0, picked.frame.size.width, picked.frame.size.height);
                CGRect clamped = CGRectIntersection(CGRectIntegral(rel), dispBounds);
                if (CGRectIsEmpty(clamped) || clamped.size.width < 1.0 || clamped.size.height < 1.0) {
                    return NULL;
                }

                NSMutableArray<SCWindow *> *excluded = [NSMutableArray array];
                if (excludedWindowNumbers.count > 0 && allWindows.count > 0) {
                    for (SCWindow *win in allWindows) {
                        if ([excludedWindowNumbers containsObject:@(win.windowID)]) {
                            [excluded addObject:win];
                        }
                    }
                }

                SCContentFilter *filter = [[SCContentFilter alloc] initWithDisplay:picked excludingWindows:excluded];
                if (!filter) return NULL;
                double scale = bestResolution
                    ? ((filter.pointPixelScale > 0.f) ? (double)filter.pointPixelScale : 2.0)
                    : 1.0;

                SCStreamConfiguration *cfg = [SCStreamConfiguration new];
                cfg.sourceRect = clamped;
                cfg.width = (size_t)fmax(1.0, llround(clamped.size.width * scale));
                cfg.height = (size_t)fmax(1.0, llround(clamped.size.height * scale));
                cfg.showsCursor = NO;
                cfg.preservesAspectRatio = NO;
                cfg.captureResolution = bestResolution ? SCCaptureResolutionBest : SCCaptureResolutionNominal;

                NSError *shotErr = nil;
                CGImageRef img = ncap_sck_capture_filter_sync(filter, cfg, 3.0, &shotErr);
                if (img) return img;
                if (usedCache) {
                    ncap_sc_invalidate_display_cache();
                    continue;
                }
                if (outErr && shotErr) *outErr = shotErr;
                return NULL;
            }
            return NULL;
        }
    }
#endif
    CGWindowImageOption opts = bestResolution ? kCGWindowImageBestResolution : kCGWindowImageNominalResolution;
    return CGWindowListCreateImage(
        reqRect,
        kCGWindowListOptionOnScreenOnly,
        kCGNullWindowID,
        opts
    );
}

int32_t ncap_capture_rect_png(
    double x,
    double y,
    double w,
    double h,
    uint32_t windowId,
    const char *outPngPath,
    char *errBuf,
    int32_t errLen
) {
    if (!outPngPath) return 0;
    NSString *path = [NSString stringWithUTF8String:outPngPath];
    CGImageRef cgImg = NULL;
    NSError *capErr = nil;
    if (windowId > 0) {
        cgImg = ncap_capture_window_cgimage_sync(windowId, &capErr);
    } else {
        CGRect rect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
        cgImg = ncap_capture_rect_cgimage_sync(rect, YES, nil, NO, &capErr);
    }
    if (!cgImg) {
        ncap_write_err(capErr, "Screen capture denied or returned null image", errBuf, errLen);
        return 0;
    }
    NSError *err = nil;
    BOOL ok = ncap_write_cgimage_png(cgImg, path, &err);
    CGImageRelease(cgImg);
    if (!ok) {
        ncap_write_err(err, "Failed to encode PNG", errBuf, errLen);
        return 0;
    }
    return 1;
}

int32_t ncap_capture_rect_bgra(
    double x,
    double y,
    double w,
    double h,
    uint8_t *outBgra,
    int32_t outCap,
    int32_t *outW,
    int32_t *outH
) {
    if (!outBgra || outCap <= 0) return 0;
    CGRect rect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
    NSSet<NSNumber *> *scrollExcluded = nil;
    @synchronized(ncap_sc_cache_lock()) {
        if (gScrollOverlayWinNums.count > 0) {
            scrollExcluded = [gScrollOverlayWinNums copy];
        }
    }
    CGImageRef cgImg = ncap_capture_rect_cgimage_sync(rect, NO, scrollExcluded, YES, nil);
    if (!cgImg) return 0;
    int32_t iw = (int32_t)CGImageGetWidth(cgImg);
    int32_t ih = (int32_t)CGImageGetHeight(cgImg);
    if (iw <= 0 || ih <= 0) {
        CGImageRelease(cgImg);
        return 0;
    }
    int32_t needed = iw * ih * 4;
    if (outW) *outW = iw;
    if (outH) *outH = ih;
    if (needed > outCap) {
        CGImageRelease(cgImg);
        return -needed;
    }
    CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
    CGContextRef ctx = CGBitmapContextCreate(
        outBgra,
        (size_t)iw,
        (size_t)ih,
        8,
        (size_t)(iw * 4),
        cs,
        kCGImageAlphaNoneSkipFirst | kCGBitmapByteOrder32Little
    );
    CGColorSpaceRelease(cs);
    if (!ctx) {
        CGImageRelease(cgImg);
        return 0;
    }
    CGContextSetBlendMode(ctx, kCGBlendModeCopy);
    CGContextDrawImage(ctx, CGRectMake(0, 0, iw, ih), cgImg);
    CGContextRelease(ctx);
    CGImageRelease(cgImg);
    // Guarantee opaque alpha byte (0xFF) on every pixel for downstream BGRA consumers
    for (int32_t i = 3; i < needed; i += 4) {
        outBgra[i] = 0xFF;
    }
    return needed;
}

void *ncap_capture_rect_bgra_alloc(
    double x,
    double y,
    double w,
    double h,
    int32_t bestResolution,
    int32_t *outW,
    int32_t *outH,
    int32_t *outByteLen
) {
    if (outW) *outW = 0;
    if (outH) *outH = 0;
    if (outByteLen) *outByteLen = 0;
    CGRect rect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
    CGImageRef cgImg = ncap_capture_rect_cgimage_sync(rect, bestResolution != 0, nil, NO, nil);
    if (!cgImg) return NULL;
    size_t iw = CGImageGetWidth(cgImg);
    size_t ih = CGImageGetHeight(cgImg);
    if (iw == 0 || ih == 0 || iw > (SIZE_MAX / 4) || (iw * 4) > (SIZE_MAX / ih)) {
        CGImageRelease(cgImg);
        return NULL;
    }
    size_t needed = iw * ih * 4;
    if (needed > (size_t)INT32_MAX) {
        CGImageRelease(cgImg);
        return NULL;
    }
    void *buf = malloc(needed);
    if (!buf) {
        CGImageRelease(cgImg);
        return NULL;
    }
    CGColorSpaceRef cs = CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
    if (!cs) cs = CGColorSpaceCreateDeviceRGB();
    CGContextRef ctx = CGBitmapContextCreate(
        buf,
        iw,
        ih,
        8,
        iw * 4,
        cs,
        kCGImageAlphaPremultipliedFirst | kCGBitmapByteOrder32Little
    );
    CGColorSpaceRelease(cs);
    if (!ctx) {
        free(buf);
        CGImageRelease(cgImg);
        return NULL;
    }
    CGContextSetBlendMode(ctx, kCGBlendModeCopy);
    CGContextSetInterpolationQuality(ctx, kCGInterpolationNone);
    CGContextDrawImage(ctx, CGRectMake(0, 0, (CGFloat)iw, (CGFloat)ih), cgImg);
    CGContextRelease(ctx);
    CGImageRelease(cgImg);
    if (outW) *outW = (int32_t)iw;
    if (outH) *outH = (int32_t)ih;
    if (outByteLen) *outByteLen = (int32_t)needed;
    return buf;
}

void ncap_free_buffer(void *ptr) {
    if (ptr) free(ptr);
}

// ---- OCR (Vision) ----

static dispatch_queue_t ncap_ocr_queue(void) {
    static dispatch_queue_t q = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        dispatch_queue_attr_t attr = dispatch_queue_attr_make_with_qos_class(DISPATCH_QUEUE_SERIAL, QOS_CLASS_UTILITY, 0);
        q = dispatch_queue_create("com.melanoxy.noteelus.capture.ocr", attr);
    });
    return q;
}

static void ncap_set_ocr_languages(VNRecognizeTextRequest *req);

void ncap_ocr_warmup(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        dispatch_async(ncap_ocr_queue(), ^{
            @autoreleasepool {
                CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
                CGContextRef ctx = CGBitmapContextCreate(NULL, 64, 32, 8, 64 * 4, cs, (CGBitmapInfo)kCGImageAlphaPremultipliedLast);
                CGColorSpaceRelease(cs);
                if (!ctx) return;
                CGContextSetRGBFillColor(ctx, 1, 1, 1, 1);
                CGContextFillRect(ctx, CGRectMake(0, 0, 64, 32));
                CGImageRef tiny = CGBitmapContextCreateImage(ctx);
                CGContextRelease(ctx);
                if (!tiny) return;
                VNRecognizeTextRequest *req = [[VNRecognizeTextRequest alloc] init];
                ncap_set_ocr_languages(req);
                VNImageRequestHandler *handler = [[VNImageRequestHandler alloc] initWithCGImage:tiny options:@{}];
                NSError *err = nil;
                [handler performRequests:@[req] error:&err];
                CGImageRelease(tiny);
            }
        });
    });
}

// The languages a picture is read in: Vision finds the one of each text where it can (macOS 13),
// Chinese included, French and English first. Before, French and English only
static void ncap_set_ocr_languages(VNRecognizeTextRequest *req) {
    req.recognitionLevel = VNRequestTextRecognitionLevelAccurate;
    req.usesLanguageCorrection = YES;
    req.recognitionLanguages = @[@"fr-FR", @"en-US"];
    if (@available(macOS 13.0, *)) req.automaticallyDetectsLanguage = YES;
}

static NSString *ncap_perform_ocr(CGImageRef cgImg, CGImagePropertyOrientation orientation, NSError **outErr) {
    if (!cgImg) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-10
                                      userInfo:@{NSLocalizedDescriptionKey: @"Invalid image for OCR"}];
        }
        return nil;
    }
    __block NSString *resultText = nil;
    __block NSError *resultErr = nil;
    dispatch_sync(ncap_ocr_queue(), ^{
        @autoreleasepool {
            __block NSError *reqErr = nil;
            __block NSMutableArray<NSString *> *lines = [NSMutableArray array];

            VNRecognizeTextRequest *req = [[VNRecognizeTextRequest alloc] initWithCompletionHandler:^(VNRequest *request, NSError *error) {
                if (error) {
                    reqErr = error;
                    return;
                }
                for (VNRecognizedTextObservation *obs in request.results) {
                    VNRecognizedText *top = [obs topCandidates:1].firstObject;
                    if (top.string.length > 0) [lines addObject:top.string];
                }
            }];
            ncap_set_ocr_languages(req);

            VNImageRequestHandler *handler = [[VNImageRequestHandler alloc] initWithCGImage:cgImg orientation:orientation options:@{}];
            NSError *performErr = nil;
            BOOL performed = [handler performRequests:@[req] error:&performErr];
            if (!performed || reqErr || performErr) {
                resultErr = reqErr ?: performErr;
                return;
            }
            resultText = [lines componentsJoinedByString:@"\n"];
        }
    });
    if (!resultText && outErr) {
        *outErr = resultErr;
    }
    return resultText;
}

static NSString *ncap_perform_ocr_on_cgimage(CGImageRef cgImg, NSError **outErr) {
    return ncap_perform_ocr(cgImg, kCGImagePropertyOrientationUp, outErr);
}

static NSString *ncap_perform_ocr_layout(CGImageRef cgImg, CGImagePropertyOrientation orientation, int32_t outCap, NSError **outErr) {
    if (!cgImg || outCap <= 1) {
        if (outErr) {
            *outErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-10
                                      userInfo:@{NSLocalizedDescriptionKey: @"Invalid image for OCR layout"}];
        }
        return nil;
    }
    __block NSString *resultText = nil;
    __block NSError *resultErr = nil;
    dispatch_sync(ncap_ocr_queue(), ^{
        @autoreleasepool {
            __block NSError *reqErr = nil;
            __block NSMutableString *out = [NSMutableString string];
            NSCharacterSet *ws = [NSCharacterSet whitespaceAndNewlineCharacterSet];

            VNRecognizeTextRequest *req = [[VNRecognizeTextRequest alloc] initWithCompletionHandler:^(VNRequest *request, NSError *error) {
                if (error) {
                    reqErr = error;
                    return;
                }
                for (VNRecognizedTextObservation *obs in request.results) {
                    if ((int32_t)out.length + 128 >= outCap) break;
                    VNRecognizedText *top = [obs topCandidates:1].firstObject;
                    if (!top || top.string.length == 0) continue;

                    CGRect lb = obs.boundingBox;
                    if (lb.size.width <= 0.0 || lb.size.height <= 0.0) continue;
                    double ll = fmax(0.0, fmin(1.0, lb.origin.x));
                    double lr = fmax(0.0, fmin(1.0, lb.origin.x + lb.size.width));
                    double lt = fmax(0.0, fmin(1.0, 1.0 - (lb.origin.y + lb.size.height)));
                    double lbBottom = fmax(0.0, fmin(1.0, 1.0 - lb.origin.y));
                    if (lr <= ll || lbBottom <= lt) continue;
                    [out appendFormat:@"L\t%.4f\t%.4f\t%.4f\t%.4f\n", ll, lt, lr, lbBottom];

                    NSString *str = top.string;
                    NSUInteger strLen = str.length;
                    NSUInteger idx = 0;
                    int wordIdx = 0;
                    BOOL inWord = NO;
                    while (idx < strLen) {
                        if ((int32_t)out.length + 64 >= outCap) break;
                        NSRange chRange = [str rangeOfComposedCharacterSequenceAtIndex:idx];
                        idx = NSMaxRange(chRange);
                        NSString *sub = [str substringWithRange:chRange];
                        BOOL isSpace = ([[sub stringByTrimmingCharactersInSet:ws] length] == 0);
                        if (isSpace) {
                            if (inWord) {
                                wordIdx++;
                                inWord = NO;
                            }
                            continue;
                        }
                        inWord = YES;
                        NSError *boxErr = nil;
                        VNRectangleObservation *box = [top boundingBoxForRange:chRange error:&boxErr];
                        if (!box) continue;
                        CGRect cb = box.boundingBox;
                        if (cb.size.width <= 0.0 || cb.size.height <= 0.0) continue;
                        double cl = fmax(0.0, fmin(1.0, cb.origin.x));
                        double cr = fmax(0.0, fmin(1.0, cb.origin.x + cb.size.width));
                        double ct = fmax(0.0, fmin(1.0, 1.0 - (cb.origin.y + cb.size.height)));
                        double cbBottom = fmax(0.0, fmin(1.0, 1.0 - cb.origin.y));
                        if (cr > cl && cbBottom > ct) {
                            [out appendFormat:@"C\t%.4f\t%.4f\t%.4f\t%.4f\t%d\n", cl, ct, cr, cbBottom, wordIdx];
                        }
                    }
                }
            }];
            ncap_set_ocr_languages(req);

            VNImageRequestHandler *handler = [[VNImageRequestHandler alloc] initWithCGImage:cgImg orientation:orientation options:@{}];
            NSError *performErr = nil;
            BOOL performed = [handler performRequests:@[req] error:&performErr];
            if (!performed || reqErr || performErr) {
                resultErr = reqErr ?: performErr;
                return;
            }
            resultText = [out copy];
        }
    });
    if (!resultText && outErr) {
        *outErr = resultErr;
    }
    return resultText;
}

int32_t ncap_ocr_image_layout(const uint8_t *bytes, int32_t len, char *outUtf8, int32_t outCap, char *errBuf, int32_t errLen) {
    if (!bytes || len <= 0 || !outUtf8 || outCap <= 1) return 0;
    @autoreleasepool {
        NSData *data = [NSData dataWithBytesNoCopy:(void *)bytes length:(NSUInteger)len freeWhenDone:NO];
        CGImageSourceRef src = CGImageSourceCreateWithData((__bridge CFDataRef)data, NULL);
        CGImageRef cgImg = src ? CGImageSourceCreateImageAtIndex(src, 0, NULL) : NULL;
        if (!cgImg) {
            if (src) CFRelease(src);
            ncap_write_err(nil, "Failed to decode image for OCR layout", errBuf, errLen);
            return 0;
        }
        NSDictionary *props = CFBridgingRelease(CGImageSourceCopyPropertiesAtIndex(src, 0, NULL));
        CFRelease(src);
        int orientation = [props[(__bridge NSString *)kCGImagePropertyOrientation] intValue];
        if (orientation < 1 || orientation > 8) orientation = 1;
        NSError *err = nil;
        NSString *layout = ncap_perform_ocr_layout(cgImg, (CGImagePropertyOrientation)orientation, outCap, &err);
        CGImageRelease(cgImg);
        if (!layout) {
            ncap_write_err(err, "Vision OCR layout failed", errBuf, errLen);
            return 0;
        }
        strlcpy(outUtf8, layout.UTF8String ?: "", (size_t)outCap);
        return 1;
    }
}

// The text of an encoded picture held in memory, turned as its Exif says: a picture of an encrypted
// container is read without a file of it on the disk
int32_t ncap_ocr_image(const uint8_t *bytes, int32_t len, char *outUtf8, int32_t outCap, char *errBuf, int32_t errLen) {
    if (!bytes || len <= 0 || !outUtf8 || outCap <= 1) return 0;
    @autoreleasepool {
        NSData *data = [NSData dataWithBytesNoCopy:(void *)bytes length:(NSUInteger)len freeWhenDone:NO];
        CGImageSourceRef src = CGImageSourceCreateWithData((__bridge CFDataRef)data, NULL);
        CGImageRef cgImg = src ? CGImageSourceCreateImageAtIndex(src, 0, NULL) : NULL;
        if (!cgImg) {
            if (src) CFRelease(src);
            ncap_write_err(nil, "Failed to decode image for OCR", errBuf, errLen);
            return 0;
        }
        NSDictionary *props = CFBridgingRelease(CGImageSourceCopyPropertiesAtIndex(src, 0, NULL));
        CFRelease(src);
        int orientation = [props[(__bridge NSString *)kCGImagePropertyOrientation] intValue];
        if (orientation < 1 || orientation > 8) orientation = 1;
        NSError *err = nil;
        NSString *joined = ncap_perform_ocr(cgImg, (CGImagePropertyOrientation)orientation, &err);
        CGImageRelease(cgImg);
        if (!joined) {
            ncap_write_err(err, "Vision OCR failed", errBuf, errLen);
            return 0;
        }
        strlcpy(outUtf8, joined.UTF8String ?: "", (size_t)outCap);
        return 1;
    }
}

int32_t ncap_ocr_png(const char *pngPath, char *outUtf8, int32_t outCap, char *errBuf, int32_t errLen) {
    if (!pngPath || !outUtf8 || outCap <= 1) return 0;
    NSString *path = [NSString stringWithUTF8String:pngPath];
    NSURL *url = [NSURL fileURLWithPath:path];
    CGImageSourceRef src = CGImageSourceCreateWithURL((__bridge CFURLRef)url, NULL);
    if (!src) {
        ncap_write_err(nil, "Failed to open image for OCR", errBuf, errLen);
        return 0;
    }
    CGImageRef cgImg = CGImageSourceCreateImageAtIndex(src, 0, NULL);
    CFRelease(src);
    if (!cgImg) {
        ncap_write_err(nil, "Failed to decode image for OCR", errBuf, errLen);
        return 0;
    }
    NSError *err = nil;
    NSString *joined = ncap_perform_ocr_on_cgimage(cgImg, &err);
    CGImageRelease(cgImg);
    if (!joined) {
        ncap_write_err(err, "Vision OCR failed", errBuf, errLen);
        return 0;
    }
    const char *utf8 = joined.UTF8String ?: "";
    strlcpy(outUtf8, utf8, (size_t)outCap);
    return 1;
}

// ---- NATIVE MULTI-MONITOR REGION SELECTOR OVERLAY ----

typedef void (*ncap_selector_result_cb)(
    int32_t status,        // 0 = cancelled, 1 = selected, -1 = error
    double x, double y, double w, double h,
    uint32_t windowId,
    int32_t videoFormat,   // 0 = MP4, 1 = GIF
    int32_t audioSource,   // 0 = NONE, 1 = MICROPHONE, 2 = SYSTEM, 3 = BOTH
    double dispX, double dispY, double dispW, double dispH,
    const uint8_t *pngBytes, int32_t pngLen,
    int32_t imgW, int32_t imgH,
    const char *ocrTextUtf8,
    const char *errUtf8
);

enum {
    NCAP_PURPOSE_SCREENSHOT = 0,
    NCAP_PURPOSE_OCR = 1,
    NCAP_PURPOSE_SCROLL_MANUAL = 2,
    NCAP_PURPOSE_VIDEO = 3,
    NCAP_PURPOSE_WEBCLIP_EASEL = 4,
};

enum {
    NCAP_SUBMODE_AREA = 0,
    NCAP_SUBMODE_WINDOW = 1,
    NCAP_SUBMODE_FULLSCREEN = 2,
};

typedef struct {
    uint32_t windowId;
    CGRect cgRect;
    NSString *owner;
    NSString *title;
} NcapWinCandidate;

@class NcapSelectorSession;
@class NcapSelectorView;

@interface NcapSelectorPanel : NSPanel
@end

@implementation NcapSelectorPanel
- (BOOL)canBecomeKeyWindow { return YES; }
- (BOOL)canBecomeMainWindow { return NO; }
@end

typedef NS_ENUM(NSInteger, NcapChipAction) {
    NcapChipModeArea = 1,
    NcapChipModeWindow = 2,
    NcapChipModeFullscreen = 3,
    NcapChipFormatMp4 = 10,
    NcapChipFormatGif = 11,
    NcapChipAudioNone = 20,
    NcapChipAudioMic = 21,
    NcapChipAudioSys = 22,
    NcapChipAudioBoth = 23,
    NcapChipCancel = 99,
};

@interface NcapToolbarChip : NSView
@property (nonatomic, assign) NcapChipAction chipAction;
@property (nonatomic, assign) BOOL active;
@property (nonatomic, assign) BOOL hovered;
@property (nonatomic, strong) NSTextField *labelField;
@property (nonatomic, strong) NSTrackingArea *tracking;
@property (nonatomic, copy) void (^onTap)(NcapChipAction action);
- (instancetype)initWithTitle:(NSString *)title action:(NcapChipAction)action active:(BOOL)active;
- (void)refreshStyle;
@end

@implementation NcapToolbarChip

- (instancetype)initWithTitle:(NSString *)title action:(NcapChipAction)action active:(BOOL)active {
    self = [super initWithFrame:NSZeroRect];
    if (self) {
        _chipAction = action;
        _active = active;
        self.wantsLayer = YES;
        self.layer.cornerRadius = 7.0;
        self.layer.masksToBounds = YES;

        NSTextField *tf = [NSTextField labelWithString:title ?: @""];
        tf.font = [NSFont systemFontOfSize:11.5 weight:NSFontWeightMedium];
        tf.alignment = NSTextAlignmentCenter;
        tf.lineBreakMode = NSLineBreakByClipping;
        [tf sizeToFit];
        _labelField = tf;
        [self addSubview:tf];

        CGFloat w = ceil(tf.frame.size.width) + 18.0;
        CGFloat h = 24.0;
        self.frame = NSMakeRect(0, 0, w, h);
        tf.frame = NSMakeRect(9.0, floor((h - tf.frame.size.height) * 0.5), ceil(tf.frame.size.width), ceil(tf.frame.size.height));
        [self refreshStyle];
    }
    return self;
}

- (BOOL)acceptsFirstMouse:(NSEvent *)event { return YES; }

- (void)updateTrackingAreas {
    [super updateTrackingAreas];
    if (self.tracking) [self removeTrackingArea:self.tracking];
    self.tracking = [[NSTrackingArea alloc] initWithRect:self.bounds
                                                 options:(NSTrackingMouseEnteredAndExited | NSTrackingActiveAlways | NSTrackingInVisibleRect)
                                                   owner:self
                                                userInfo:nil];
    [self addTrackingArea:self.tracking];
}

- (void)mouseEntered:(NSEvent *)event {
    self.hovered = YES;
    [self refreshStyle];
}

- (void)mouseExited:(NSEvent *)event {
    self.hovered = NO;
    [self refreshStyle];
}

- (void)mouseDown:(NSEvent *)event {
    // Consume so parent view does not begin a drag
}

- (void)mouseUp:(NSEvent *)event {
    NSPoint p = [self convertPoint:event.locationInWindow fromView:nil];
    if (NSPointInRect(p, self.bounds) && self.onTap) {
        self.onTap(self.chipAction);
    }
}

- (void)refreshStyle {
    if (self.active) {
        self.layer.backgroundColor = [NSColor colorWithRed:0.294 green:0.639 blue:1.0 alpha:0.92].CGColor;
        self.labelField.textColor = [NSColor whiteColor];
    } else if (self.hovered) {
        self.layer.backgroundColor = [NSColor colorWithWhite:1.0 alpha:0.16].CGColor;
        self.labelField.textColor = [NSColor whiteColor];
    } else {
        self.layer.backgroundColor = [NSColor colorWithWhite:1.0 alpha:0.06].CGColor;
        self.labelField.textColor = [NSColor colorWithWhite:1.0 alpha:0.86];
    }
}

@end

@interface NcapSelectorToolbarView : NSVisualEffectView
@property (nonatomic, weak) NcapSelectorSession *session;
@property (nonatomic, strong) NSTrackingArea *toolbarTrackingArea;
- (instancetype)initWithSession:(NcapSelectorSession *)session;
- (void)rebuild;
@end

@interface NcapSelectorView : NSView
@property (nonatomic, weak) NcapSelectorSession *session;
@property (nonatomic, assign) NSUInteger screenIndex;
@property (nonatomic, assign) CGRect screenCgFrame;
@property (nonatomic, assign) CGFloat topBarInset;
@property (nonatomic, assign) CGImageRef frozenImage;
@property (nonatomic, strong) CALayer *backdropLayer;
@property (nonatomic, strong) CAShapeLayer *scrimLayer;
@property (nonatomic, strong) CAShapeLayer *guidesLayer;
@property (nonatomic, strong) CAShapeLayer *selectionOuterLayer;
@property (nonatomic, strong) CAShapeLayer *selectionInnerLayer;
@property (nonatomic, strong) NSView *sizePillView;
@property (nonatomic, strong) NSTextField *sizePillLabel;
@property (nonatomic, strong) NSTrackingArea *trackingArea;
@property (nonatomic, assign) BOOL hasPointer;
@property (nonatomic, assign) NSPoint pointerLocal;
@property (nonatomic, assign) BOOL isDragging;
@property (nonatomic, assign) NSPoint dragStartLocal;
@property (nonatomic, assign) NSPoint dragEndLocal;
@property (nonatomic, assign) NSPoint lastDragLocal;
@property (nonatomic, assign) BOOL hasHoveredWindow;
@property (nonatomic, assign) NSRect hoveredWindowLocal;
@property (nonatomic, assign) uint32_t hoveredWindowId;
@property (nonatomic, copy) NSString *hoveredWindowCaption;
- (instancetype)initWithFrame:(NSRect)frame
                      session:(NcapSelectorSession *)session
                  screenIndex:(NSUInteger)screenIndex
                screenCgFrame:(CGRect)cgFrame
                  topBarInset:(CGFloat)topInset
                 backingScale:(CGFloat)backingScale
                  frozenImage:(CGImageRef)frozenImg;
- (BOOL)isPointOverToolbar:(NSPoint)localPt;
- (NSCursor *)desiredCursorForLocalPoint:(NSPoint)localPt;
- (void)updateOverlayLayers;
- (void)animateScrimIn;
@end

@interface NcapSelectorSession : NSObject
@property (nonatomic, assign) uint64_t token;
@property (nonatomic, assign) int32_t purpose;
@property (nonatomic, assign) int32_t subMode;
@property (nonatomic, assign) BOOL showCrosshair;
@property (nonatomic, assign) int32_t videoFormat;
@property (nonatomic, assign) int32_t audioSource;
@property (nonatomic, assign) ncap_selector_result_cb callback;
@property (nonatomic, assign) BOOL finished;
@property (nonatomic, assign) BOOL spacePressed;
@property (nonatomic, assign) BOOL spaceKeyHeld;
@property (nonatomic, assign) NSUInteger activeScreenIndex;
@property (nonatomic, strong) NSMutableArray<NcapSelectorPanel *> *panels;
@property (nonatomic, strong) NSMutableArray<NcapSelectorView *> *views;
@property (nonatomic, strong) NSMutableSet<NSNumber *> *excludedWindowNumbers;
@property (nonatomic, strong) NcapSelectorToolbarView *toolbarView;
@property (nonatomic, strong) NSArray<NSDictionary *> *cachedWindowInfos;
@property (nonatomic, strong) id keyDownMonitor;
@property (nonatomic, strong) id keyUpMonitor;
@property (nonatomic, strong) id mouseMovedGlobalMonitor;
@property (nonatomic, strong) id mouseMovedLocalMonitor;
@property (nonatomic, strong) id screenParamsObserver;
@property (nonatomic, strong) NSTimer *hoverTimer;
@property (nonatomic, assign) BOOL hasLastHoverMouse;
@property (nonatomic, assign) NSPoint lastHoverMouse;
@property (nonatomic, assign) EventHotKeyRef spaceHotKeyRef;
@property (nonatomic, assign) EventHandlerRef spaceEventHandlerRef;
- (BOOL)supportsWindowMode;
- (BOOL)isAnyViewDragging;
- (void)handleSpaceKeyDown;
- (void)handleSpaceKeyUp;
- (void)setSubModeAndRefresh:(int32_t)newSubMode;
- (void)updatePointerHoverForGlobalMouseOnMain:(NSPoint)mouse force:(BOOL)force;
- (void)refreshPointerHoverOnMain;
- (void)handleChipAction:(NcapChipAction)action;
- (void)setActiveScreen:(NSUInteger)index;
- (void)updateWindowHoverAtGlobalCgPoint:(NSPoint)globalPt inView:(NcapSelectorView *)view;
- (void)commitSelectionInView:(NcapSelectorView *)view
                    localRect:(NSRect)localRect
                     windowId:(uint32_t)windowId;
- (void)cancel;
@end

static NcapSelectorSession *gActiveSelectorSession = nil;
static uint64_t gNextSelectorToken = 1;
static ncap_selector_result_cb gPendingSelectorCb = NULL;
static EventHotKeyRef gSelectorEscHotKeyRef = NULL;
static EventHandlerRef gSelectorEscEventHandlerRef = NULL;
static __weak NSPanel *gActiveOcrProgressHud = nil;
static _Atomic uint64_t gOcrHudGen = 0;

static void ncap_post_appkit_wakeup_on_main(void) {
    if (!NSApp) return;
    [NSApp updateWindows];
    NSEvent *wakeup = [NSEvent otherEventWithType:NSEventTypeApplicationDefined
                                         location:NSZeroPoint
                                    modifierFlags:0
                                        timestamp:0.0
                                     windowNumber:0
                                          context:nil
                                          subtype:0
                                            data1:0
                                            data2:0];
    if (wakeup) {
        [NSApp postEvent:wakeup atStart:NO];
    }
}

static void ncap_dismiss_ocr_progress_hud_on_main(void) {
    atomic_fetch_add(&gOcrHudGen, 1);
    NSPanel *hud = gActiveOcrProgressHud;
    gActiveOcrProgressHud = nil;
    if (hud) {
        hud.ignoresMouseEvents = YES;
        hud.alphaValue = 0.0;
        hud.floatingPanel = NO;
        hud.level = NSNormalWindowLevel;
        [hud orderOut:nil];
        hud.contentView = nil;
        [hud close];
        [CATransaction flush];
        ncap_post_appkit_wakeup_on_main();
    }
}

static BOOL ncap_has_active_or_pending_selector_on_main(void) {
    return (gActiveSelectorSession != nil || gPendingSelectorCb != NULL);
}

void ncap_selector_cancel(void);

static NSCursor *ncap_window_capture_cursor(void) {
    static NSCursor *cursor = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        NSImage *symbol = nil;
        if (@available(macOS 11.0, *)) {
            symbol = [NSImage imageWithSystemSymbolName:@"camera.fill" accessibilityDescription:nil];
        }
        if (symbol) {
            NSSize imgSize = NSMakeSize(28.0, 24.0);
            NSImage *rendered = [NSImage imageWithSize:imgSize flipped:NO drawingHandler:^BOOL(NSRect dstRect) {
                NSImageSymbolConfiguration *cfg = [NSImageSymbolConfiguration configurationWithPointSize:16.0 weight:NSFontWeightMedium];
                NSImage *sized = [symbol imageWithSymbolConfiguration:cfg] ?: symbol;
                NSSize symSz = sized.size;
                CGFloat sw = symSz.width > 0.0 ? symSz.width : 18.0;
                CGFloat sh = symSz.height > 0.0 ? symSz.height : 15.0;
                NSRect symRect = NSMakeRect(
                    floor((dstRect.size.width - sw) * 0.5),
                    floor((dstRect.size.height - sh) * 0.5),
                    sw,
                    sh
                );

                NSImage *(^tintedSymbol)(NSColor *) = ^NSImage *(NSColor *color) {
                    return [NSImage imageWithSize:symRect.size flipped:NO drawingHandler:^BOOL(NSRect r) {
                        [sized drawInRect:r fromRect:NSZeroRect operation:NSCompositingOperationSourceOver fraction:1.0];
                        [color set];
                        NSRectFillUsingOperation(r, NSCompositingOperationSourceAtop);
                        return YES;
                    }];
                };

                NSImage *whiteSym = tintedSymbol([NSColor whiteColor]);
                NSImage *darkSym = tintedSymbol([NSColor colorWithRed:0.11 green:0.12 blue:0.14 alpha:1.0]);

                [NSGraphicsContext saveGraphicsState];
                NSShadow *shadow = [[NSShadow alloc] init];
                shadow.shadowOffset = NSMakeSize(0.0, -1.0);
                shadow.shadowBlurRadius = 2.0;
                shadow.shadowColor = [NSColor colorWithWhite:0.0 alpha:0.45];
                [shadow set];
                const CGFloat offsets[8][2] = {
                    {-1.5, 0.0}, {1.5, 0.0}, {0.0, -1.5}, {0.0, 1.5},
                    {-1.1, -1.1}, {1.1, -1.1}, {-1.1, 1.1}, {1.1, 1.1}
                };
                for (int i = 0; i < 8; i++) {
                    NSRect r = NSOffsetRect(symRect, offsets[i][0], offsets[i][1]);
                    [whiteSym drawInRect:r fromRect:NSZeroRect operation:NSCompositingOperationSourceOver fraction:1.0];
                }
                [NSGraphicsContext restoreGraphicsState];

                [darkSym drawInRect:symRect fromRect:NSZeroRect operation:NSCompositingOperationSourceOver fraction:1.0];
                return YES;
            }];
            cursor = [[NSCursor alloc] initWithImage:rendered hotSpot:NSMakePoint(14.0, 12.0)];
        } else {
            cursor = [NSCursor pointingHandCursor];
        }
    });
    return cursor;
}

static OSStatus ncap_selector_space_hotkey_handler(EventHandlerCallRef nextHandler, EventRef event, void *userData) {
    (void)nextHandler;
    (void)userData;
    EventHotKeyID hkId = {0, 0};
    OSStatus status = GetEventParameter(
        event,
        kEventParamDirectObject,
        typeEventHotKeyID,
        NULL,
        sizeof(hkId),
        NULL,
        &hkId
    );
    if (status != noErr || hkId.signature != 'NTLS') {
        return eventNotHandledErr;
    }
    UInt32 kind = GetEventKind(event);
    if (hkId.id == 3 && kind == kEventHotKeyPressed) {
        if (ncap_has_active_or_pending_selector_on_main()) {
            ncap_selector_cancel();
            return noErr;
        }
        return eventNotHandledErr;
    }
    NcapSelectorSession *sess = gActiveSelectorSession;
    if (!sess || sess.finished || hkId.id != 1) {
        return eventNotHandledErr;
    }
    if (kind == kEventHotKeyPressed) {
        [sess handleSpaceKeyDown];
        return noErr;
    } else if (kind == kEventHotKeyReleased) {
        [sess handleSpaceKeyUp];
        return noErr;
    }
    return eventNotHandledErr;
}

static void ncap_install_selector_escape_hotkey_on_main(void) {
    if (gSelectorEscHotKeyRef != NULL) return;
    if (gSelectorEscEventHandlerRef != NULL) {
        RemoveEventHandler(gSelectorEscEventHandlerRef);
        gSelectorEscEventHandlerRef = NULL;
    }
    EventTargetRef appTarget = GetApplicationEventTarget();
    if (!appTarget) return;
    EventTypeSpec escSpecs[1] = {
        { kEventClassKeyboard, kEventHotKeyPressed },
    };
    EventHandlerRef handlerRef = NULL;
    if (InstallEventHandler(appTarget, ncap_selector_space_hotkey_handler, 1, escSpecs, NULL, &handlerRef) == noErr) {
        EventHotKeyID hkId = { 'NTLS', 3 };
        EventHotKeyRef hkRef = NULL;
        if (RegisterEventHotKey(kVK_Escape, 0, hkId, appTarget, 0, &hkRef) == noErr && hkRef != NULL) {
            gSelectorEscEventHandlerRef = handlerRef;
            gSelectorEscHotKeyRef = hkRef;
        } else {
            if (hkRef != NULL) {
                UnregisterEventHotKey(hkRef);
            }
            RemoveEventHandler(handlerRef);
        }
    }
}

static void ncap_remove_selector_escape_hotkey_on_main(void) {
    if (gSelectorEscHotKeyRef) {
        UnregisterEventHotKey(gSelectorEscHotKeyRef);
        gSelectorEscHotKeyRef = NULL;
    }
    if (gSelectorEscEventHandlerRef) {
        RemoveEventHandler(gSelectorEscEventHandlerRef);
        gSelectorEscEventHandlerRef = NULL;
    }
}

static CGRect ncap_screen_to_cg_rect(NSScreen *screen) {
    NSScreen *primary = [NSScreen screens].firstObject;
    CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
    NSRect sf = screen.frame;
    CGFloat cgY = primaryH - (sf.origin.y + sf.size.height);
    return CGRectMake(sf.origin.x, cgY, sf.size.width, sf.size.height);
}

static void ncap_capture_screens_async(
    NSArray<NSDictionary *> *screenSpecs,
    NSSet<NSNumber *> *excludedWindowNumbers,
    double timeoutSec,
    void (^completionOnMain)(NSDictionary<NSNumber *, id> *frozenByDisplayId)
) {
    if (screenSpecs.count == 0) {
        ncap_run_on_main_async(^{ completionOnMain(@{}); });
        return;
    }

    NSMutableDictionary<NSNumber *, id> *partialResults = [NSMutableDictionary dictionaryWithCapacity:screenSpecs.count];
    __block BOOL finishedOnMain = NO;
    void (^deliverOnMain)(NSDictionary<NSNumber *, id> *) = ^(NSDictionary<NSNumber *, id> *map) {
        ncap_run_on_main_async(^{
            if (finishedOnMain) return;
            finishedOnMain = YES;
            completionOnMain(map ?: @{});
        });
    };

    int64_t timeoutNs = (int64_t)(fmax(0.3, timeoutSec) * (double)NSEC_PER_SEC);
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, timeoutNs), dispatch_get_main_queue(), ^{
        if (finishedOnMain) return;
        finishedOnMain = YES;
        NSDictionary<NSNumber *, id> *snapshot = nil;
        @synchronized(partialResults) {
            snapshot = [partialResults copy];
        }
        completionOnMain(snapshot ?: @{});
    });

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (ncap_sck_screenshot_available()) {
        if (@available(macOS 14.0, *)) {
            if (!CGPreflightScreenCaptureAccess()) {
                deliverOnMain(@{});
                return;
            }
            [SCShareableContent getShareableContentExcludingDesktopWindows:NO
                                                       onScreenWindowsOnly:YES
                                                         completionHandler:^(SCShareableContent *sc, NSError *err) {
                if (err || !sc || sc.displays.count == 0) {
                    deliverOnMain(@{});
                    return;
                }
                @synchronized(ncap_sc_cache_lock()) {
                    gCachedScDisplays = [sc.displays copy];
                    gCachedScWindows = [sc.windows copy];
                    gCachedScDisplaysAt = CFAbsoluteTimeGetCurrent();
                }
                NSMutableArray<SCWindow *> *excluded = [NSMutableArray array];
                if (excludedWindowNumbers.count > 0 && sc.windows.count > 0) {
                    for (SCWindow *win in sc.windows) {
                        if ([excludedWindowNumbers containsObject:@(win.windowID)]) {
                            [excluded addObject:win];
                        }
                    }
                }
                dispatch_group_t grp = dispatch_group_create();
                for (NSDictionary *spec in screenSpecs) {
                    CGDirectDisplayID targetId = (CGDirectDisplayID)[spec[@"displayID"] unsignedIntValue];
                    double specScale = [spec[@"scale"] doubleValue];
                    SCDisplay *picked = nil;
                    for (SCDisplay *d in sc.displays) {
                        if (d.displayID == targetId) {
                            picked = d;
                            break;
                        }
                    }
                    if (!picked && screenSpecs.count == 1) {
                        picked = sc.displays.firstObject;
                    }
                    if (!picked) continue;

                    SCContentFilter *filter = [[SCContentFilter alloc] initWithDisplay:picked excludingWindows:excluded];
                    if (!filter) continue;
                    double scale = (specScale > 0.0)
                        ? specScale
                        : ((filter.pointPixelScale > 0.f) ? (double)filter.pointPixelScale : 2.0);
                    SCStreamConfiguration *cfg = [SCStreamConfiguration new];
                    cfg.width = (size_t)fmax(1.0, llround((double)picked.width * scale));
                    cfg.height = (size_t)fmax(1.0, llround((double)picked.height * scale));
                    cfg.showsCursor = NO;
                    cfg.preservesAspectRatio = YES;
                    cfg.captureResolution = SCCaptureResolutionBest;

                    NSNumber *key = @(targetId);
                    dispatch_group_enter(grp);
                    [SCScreenshotManager captureImageWithFilter:filter
                                                  configuration:cfg
                                              completionHandler:^(CGImageRef captured, NSError *serr) {
                        if (captured) {
                            id boxed = (__bridge_transfer id)CGImageRetain(captured);
                            @synchronized(partialResults) {
                                partialResults[key] = boxed;
                            }
                        }
                        dispatch_group_leave(grp);
                    }];
                }
                dispatch_group_notify(grp, dispatch_get_main_queue(), ^{
                    NSDictionary<NSNumber *, id> *snapshot = nil;
                    @synchronized(partialResults) {
                        snapshot = [partialResults copy];
                    }
                    deliverOnMain(snapshot);
                });
            }];
            return;
        }
    }
#endif

    // macOS 11-13 fallback: run off the main thread so AppKit/AWT can never hang
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        @autoreleasepool {
            for (NSDictionary *spec in screenSpecs) {
                NSNumber *key = spec[@"displayID"];
                CGRect cgFrame = CGRectMake(
                    [spec[@"x"] doubleValue],
                    [spec[@"y"] doubleValue],
                    [spec[@"w"] doubleValue],
                    [spec[@"h"] doubleValue]
                );
                CGImageRef img = CGWindowListCreateImage(
                    cgFrame,
                    kCGWindowListOptionOnScreenOnly,
                    kCGNullWindowID,
                    kCGWindowImageBestResolution
                );
                if (img) {
                    id boxed = (__bridge_transfer id)img;
                    @synchronized(partialResults) {
                        partialResults[key] = boxed;
                    }
                }
            }
            NSDictionary<NSNumber *, id> *snapshot = nil;
            @synchronized(partialResults) {
                snapshot = [partialResults copy];
            }
            deliverOnMain(snapshot);
        }
    });
}

@implementation NcapSelectorToolbarView

- (instancetype)initWithSession:(NcapSelectorSession *)session {
    self = [super initWithFrame:NSZeroRect];
    if (self) {
        _session = session;
        self.appearance = [NSAppearance appearanceNamed:NSAppearanceNameVibrantDark];
        self.material = NSVisualEffectMaterialHUDWindow;
        self.blendingMode = NSVisualEffectBlendingModeWithinWindow;
        self.state = NSVisualEffectStateActive;
        self.wantsLayer = YES;
        self.layer.cornerRadius = 12.0;
        self.layer.masksToBounds = YES;
        self.layer.borderWidth = 0.75;
        self.layer.borderColor = [NSColor colorWithWhite:1.0 alpha:0.16].CGColor;
        [self rebuild];
    }
    return self;
}

- (BOOL)acceptsFirstMouse:(NSEvent *)event { return YES; }

- (void)resetCursorRects {
    [self addCursorRect:self.bounds cursor:[NSCursor arrowCursor]];
}

- (void)updateTrackingAreas {
    [super updateTrackingAreas];
    if (self.toolbarTrackingArea) {
        [self removeTrackingArea:self.toolbarTrackingArea];
    }
    self.toolbarTrackingArea = [[NSTrackingArea alloc] initWithRect:self.bounds
                                                            options:(NSTrackingCursorUpdate | NSTrackingActiveAlways | NSTrackingInVisibleRect)
                                                              owner:self
                                                           userInfo:nil];
    [self addTrackingArea:self.toolbarTrackingArea];
}

- (void)cursorUpdate:(NSEvent *)event {
    (void)event;
    [[NSCursor arrowCursor] set];
}

- (void)mouseDown:(NSEvent *)event {}
- (void)mouseDragged:(NSEvent *)event {}
- (void)mouseUp:(NSEvent *)event {}

- (void)rebuild {
    for (NSView *sub in [self.subviews copy]) {
        [sub removeFromSuperview];
    }
    NcapSelectorSession *sess = self.session;
    if (!sess) return;

    NSString *hint = @"Screenshot";
    switch (sess.purpose) {
        case NCAP_PURPOSE_SCREENSHOT: hint = @"Screenshot"; break;
        case NCAP_PURPOSE_OCR: hint = @"OCR texte"; break;
        case NCAP_PURPOSE_SCROLL_MANUAL: hint = @"Scroll manuel : tracez la zone"; break;
        case NCAP_PURPOSE_VIDEO: hint = @"Vidéo"; break;
        case NCAP_PURPOSE_WEBCLIP_EASEL: hint = @"Webclip : tracez la carte"; break;
    }

    NSMutableArray<NSView *> *items = [NSMutableArray array];
    NSTextField *titleLabel = [NSTextField labelWithString:hint];
    titleLabel.font = [NSFont systemFontOfSize:12.0 weight:NSFontWeightSemibold];
    titleLabel.textColor = [NSColor whiteColor];
    [titleLabel sizeToFit];
    [items addObject:titleLabel];

    __weak NcapSelectorSession *weakSess = sess;
    void (^addChip)(NSString *, NcapChipAction, BOOL) = ^(NSString *title, NcapChipAction action, BOOL active) {
        NcapToolbarChip *chip = [[NcapToolbarChip alloc] initWithTitle:title action:action active:active];
        chip.onTap = ^(NcapChipAction act) {
            [weakSess handleChipAction:act];
        };
        [items addObject:chip];
    };

    if (sess.purpose == NCAP_PURPOSE_SCREENSHOT || sess.purpose == NCAP_PURPOSE_VIDEO) {
        addChip(@"Zone", NcapChipModeArea, sess.subMode == NCAP_SUBMODE_AREA);
        addChip(@"Fenêtre (Espace)", NcapChipModeWindow, sess.subMode == NCAP_SUBMODE_WINDOW);
        addChip(@"Plein écran", NcapChipModeFullscreen, sess.subMode == NCAP_SUBMODE_FULLSCREEN);
    }

    if (sess.purpose == NCAP_PURPOSE_VIDEO) {
        addChip(@"MP4", NcapChipFormatMp4, sess.videoFormat == 0);
        addChip(@"GIF", NcapChipFormatGif, sess.videoFormat == 1);
        if (sess.videoFormat == 0) {
            addChip(@"Muet", NcapChipAudioNone, sess.audioSource == 0);
            addChip(@"Micro", NcapChipAudioMic, sess.audioSource == 1);
            addChip(@"Système", NcapChipAudioSys, sess.audioSource == 2);
            addChip(@"Les 2", NcapChipAudioBoth, sess.audioSource == 3);
        }
    }

    addChip(@"Échap", NcapChipCancel, NO);

    CGFloat padX = 12.0;
    CGFloat padY = 7.0;
    CGFloat gap = 6.0;
    CGFloat barH = 24.0 + padY * 2.0;
    CGFloat x = padX;
    for (NSUInteger i = 0; i < items.count; i++) {
        NSView *v = items[i];
        CGFloat vw = ceil(v.frame.size.width);
        CGFloat vh = ceil(v.frame.size.height);
        CGFloat vy = floor((barH - vh) * 0.5);
        v.frame = NSMakeRect(x, vy, vw, vh);
        [self addSubview:v];
        x += vw + (i + 1 < items.count ? gap : 0.0);
        if (i == 0 && items.count > 1) {
            x += 4.0;
        }
    }
    CGFloat totalW = x + padX;
    self.frame = NSMakeRect(0, 0, totalW, barH);
}

@end

@implementation NcapSelectorView

- (instancetype)initWithFrame:(NSRect)frame
                      session:(NcapSelectorSession *)session
                  screenIndex:(NSUInteger)screenIndex
                screenCgFrame:(CGRect)cgFrame
                  topBarInset:(CGFloat)topInset
                 backingScale:(CGFloat)backingScale
                  frozenImage:(CGImageRef)frozenImg {
    self = [super initWithFrame:frame];
    if (self) {
        _session = session;
        _screenIndex = screenIndex;
        _screenCgFrame = cgFrame;
        _topBarInset = topInset;
        _frozenImage = frozenImg ? CGImageRetain(frozenImg) : NULL;

        CGFloat scale = (backingScale > 0.0) ? backingScale : 2.0;
        self.wantsLayer = YES;
        CALayer *root = self.layer;
        root.contentsScale = scale;

        CALayer *backdrop = [CALayer layer];
        backdrop.frame = self.bounds;
        backdrop.contentsGravity = kCAGravityResize;
        backdrop.contentsScale = scale;
        if (_frozenImage) {
            backdrop.contents = (__bridge id)_frozenImage;
        }
        [root addSublayer:backdrop];
        _backdropLayer = backdrop;

        CAShapeLayer *scrim = [CAShapeLayer layer];
        scrim.frame = self.bounds;
        scrim.contentsScale = scale;
        scrim.fillRule = kCAFillRuleEvenOdd;
        scrim.fillColor = [NSColor colorWithWhite:0.0 alpha:0.34].CGColor;
        [root addSublayer:scrim];
        _scrimLayer = scrim;

        CAShapeLayer *guides = [CAShapeLayer layer];
        guides.frame = self.bounds;
        guides.contentsScale = scale;
        guides.strokeColor = [NSColor colorWithWhite:1.0 alpha:0.26].CGColor;
        guides.lineWidth = 1.0;
        guides.fillColor = nil;
        [root addSublayer:guides];
        _guidesLayer = guides;

        CAShapeLayer *outer = [CAShapeLayer layer];
        outer.frame = self.bounds;
        outer.contentsScale = scale;
        outer.strokeColor = [NSColor colorWithWhite:0.0 alpha:0.42].CGColor;
        outer.lineWidth = 2.5;
        outer.fillColor = nil;
        [root addSublayer:outer];
        _selectionOuterLayer = outer;

        CAShapeLayer *inner = [CAShapeLayer layer];
        inner.frame = self.bounds;
        inner.contentsScale = scale;
        inner.strokeColor = [NSColor colorWithRed:0.294 green:0.639 blue:1.0 alpha:0.95].CGColor;
        inner.lineWidth = 1.5;
        inner.fillColor = nil;
        [root addSublayer:inner];
        _selectionInnerLayer = inner;

        NSView *pill = [[NSView alloc] initWithFrame:NSZeroRect];
        pill.wantsLayer = YES;
        pill.layer.backgroundColor = [NSColor colorWithRed:0.07 green:0.08 blue:0.095 alpha:0.88].CGColor;
        pill.layer.cornerRadius = 6.0;
        pill.layer.borderWidth = 0.5;
        pill.layer.borderColor = [NSColor colorWithWhite:1.0 alpha:0.14].CGColor;
        pill.hidden = YES;

        NSTextField *pillLabel = [NSTextField labelWithString:@""];
        pillLabel.font = [NSFont monospacedDigitSystemFontOfSize:11.5 weight:NSFontWeightMedium];
        pillLabel.textColor = [NSColor whiteColor];
        pillLabel.lineBreakMode = NSLineBreakByTruncatingTail;
        [pill addSubview:pillLabel];
        [self addSubview:pill];

        _sizePillView = pill;
        _sizePillLabel = pillLabel;

        [self updateOverlayLayers];
    }
    return self;
}

- (void)viewDidChangeBackingProperties {
    [super viewDidChangeBackingProperties];
    CGFloat scale = (self.window && self.window.backingScaleFactor > 0.0) ? self.window.backingScaleFactor : 2.0;
    self.layer.contentsScale = scale;
    self.backdropLayer.contentsScale = scale;
    self.scrimLayer.contentsScale = scale;
    self.guidesLayer.contentsScale = scale;
    self.selectionOuterLayer.contentsScale = scale;
    self.selectionInnerLayer.contentsScale = scale;
}

- (void)dealloc {
    if (_frozenImage) {
        CGImageRelease(_frozenImage);
        _frozenImage = NULL;
    }
}

- (BOOL)isFlipped { return NO; }
- (BOOL)acceptsFirstMouse:(NSEvent *)event { return YES; }
- (BOOL)acceptsFirstResponder { return YES; }

- (void)resetCursorRects {
    NSCursor *cursor = (self.session.subMode == NCAP_SUBMODE_WINDOW)
        ? ncap_window_capture_cursor()
        : [NSCursor crosshairCursor];
    NSRect bounds = self.bounds;
    NcapSelectorToolbarView *tb = self.session.toolbarView;
    if (!tb || tb.superview != self || tb.hidden || NSIsEmptyRect(tb.frame)) {
        [self addCursorRect:bounds cursor:cursor];
        return;
    }
    NSRect tbRect = NSIntersectionRect(bounds, tb.frame);
    if (NSIsEmptyRect(tbRect)) {
        [self addCursorRect:bounds cursor:cursor];
        return;
    }
    CGFloat bMinX = NSMinX(bounds), bMaxX = NSMaxX(bounds);
    CGFloat bMinY = NSMinY(bounds), bMaxY = NSMaxY(bounds);
    CGFloat tMinX = NSMinX(tbRect), tMaxX = NSMaxX(tbRect);
    CGFloat tMinY = NSMinY(tbRect), tMaxY = NSMaxY(tbRect);
    if (bMaxY > tMaxY) {
        [self addCursorRect:NSMakeRect(bMinX, tMaxY, bMaxX - bMinX, bMaxY - tMaxY) cursor:cursor];
    }
    if (tMinY > bMinY) {
        [self addCursorRect:NSMakeRect(bMinX, bMinY, bMaxX - bMinX, tMinY - bMinY) cursor:cursor];
    }
    if (tMinX > bMinX) {
        [self addCursorRect:NSMakeRect(bMinX, tMinY, tMinX - bMinX, tMaxY - tMinY) cursor:cursor];
    }
    if (bMaxX > tMaxX) {
        [self addCursorRect:NSMakeRect(tMaxX, tMinY, bMaxX - tMaxX, tMaxY - tMinY) cursor:cursor];
    }
}

- (void)updateTrackingAreas {
    [super updateTrackingAreas];
    if (self.trackingArea) [self removeTrackingArea:self.trackingArea];
    NSTrackingAreaOptions opts = (NSTrackingMouseMoved | NSTrackingMouseEnteredAndExited | NSTrackingCursorUpdate | NSTrackingActiveAlways | NSTrackingInVisibleRect);
    if (self.window && NSPointInRect([NSEvent mouseLocation], self.window.frame)) {
        opts |= NSTrackingAssumeInside;
    }
    self.trackingArea = [[NSTrackingArea alloc] initWithRect:self.bounds
                                                     options:opts
                                                       owner:self
                                                    userInfo:nil];
    [self addTrackingArea:self.trackingArea];
}

- (NSPoint)clampLocalPoint:(NSPoint)pt {
    CGFloat x = fmax(0.0, fmin(self.bounds.size.width, pt.x));
    CGFloat y = fmax(0.0, fmin(self.bounds.size.height, pt.y));
    return NSMakePoint(x, y);
}

- (NSRect)normalizedDragRect {
    CGFloat x1 = fmin(self.dragStartLocal.x, self.dragEndLocal.x);
    CGFloat y1 = fmin(self.dragStartLocal.y, self.dragEndLocal.y);
    CGFloat x2 = fmax(self.dragStartLocal.x, self.dragEndLocal.x);
    CGFloat y2 = fmax(self.dragStartLocal.y, self.dragEndLocal.y);
    return NSMakeRect(x1, y1, x2 - x1, y2 - y1);
}

- (BOOL)isPointOverToolbar:(NSPoint)localPt {
    NcapSelectorToolbarView *tb = self.session.toolbarView;
    if (!tb || tb.superview != self) return NO;
    return NSPointInRect(localPt, tb.frame);
}

- (void)animateScrimIn {
    self.scrimLayer.opacity = 0.0f;
    CABasicAnimation *fade = [CABasicAnimation animationWithKeyPath:@"opacity"];
    fade.fromValue = @(0.0);
    fade.toValue = @(1.0);
    fade.duration = 0.08;
    fade.timingFunction = [CAMediaTimingFunction functionWithName:kCAMediaTimingFunctionEaseOut];
    [self.scrimLayer addAnimation:fade forKey:@"fadeIn"];
    self.scrimLayer.opacity = 1.0f;
}

- (void)updateOverlayLayers {
    NcapSelectorSession *sess = self.session;
    if (!sess || sess.finished) return;
    [CATransaction begin];
    [CATransaction setDisableActions:YES];

    NSRect bounds = self.bounds;
    self.backdropLayer.frame = bounds;
    self.scrimLayer.frame = bounds;
    self.guidesLayer.frame = bounds;
    self.selectionOuterLayer.frame = bounds;
    self.selectionInnerLayer.frame = bounds;

    BOOL showArea = (sess.subMode == NCAP_SUBMODE_AREA && self.isDragging);
    BOOL showWindow = (sess.subMode == NCAP_SUBMODE_WINDOW && self.hasHoveredWindow);

    if (showArea) {
        NSRect sel = [self normalizedDragRect];
        if (sel.size.width > 1.5 && sel.size.height > 1.5) {
            CGMutablePathRef scrimPath = CGPathCreateMutable();
            CGPathAddRect(scrimPath, NULL, bounds);
            CGPathAddRect(scrimPath, NULL, sel);
            self.scrimLayer.path = scrimPath;
            CGPathRelease(scrimPath);

            CGPathRef selPath = CGPathCreateWithRect(sel, NULL);
            self.selectionOuterLayer.path = selPath;
            self.selectionInnerLayer.path = selPath;
            self.selectionInnerLayer.fillColor = nil;
            CGPathRelease(selPath);
        } else {
            CGPathRef full = CGPathCreateWithRect(bounds, NULL);
            self.scrimLayer.path = full;
            CGPathRelease(full);
            self.selectionOuterLayer.path = NULL;
            self.selectionInnerLayer.path = NULL;
        }
        self.guidesLayer.path = NULL;

        if (sel.size.width >= 12.0 && sel.size.height >= 12.0) {
            self.sizePillLabel.stringValue = [NSString stringWithFormat:@"%ld × %ld", (long)llround(sel.size.width), (long)llround(sel.size.height)];
            [self.sizePillLabel sizeToFit];
            CGFloat pw = ceil(self.sizePillLabel.frame.size.width) + 14.0;
            CGFloat ph = 22.0;
            self.sizePillLabel.frame = NSMakeRect(7.0, floor((ph - self.sizePillLabel.frame.size.height) * 0.5), ceil(self.sizePillLabel.frame.size.width), ceil(self.sizePillLabel.frame.size.height));
            CGFloat px = NSMaxX(sel) - pw;
            if (px < 8.0) px = NSMinX(sel);
            px = fmax(8.0, fmin(bounds.size.width - pw - 8.0, px));
            CGFloat py = NSMinY(sel) - ph - 8.0;
            if (py < 8.0) py = NSMinY(sel) + 8.0;
            py = fmax(8.0, fmin(bounds.size.height - ph - 8.0, py));
            self.sizePillView.frame = NSMakeRect(px, py, pw, ph);
            self.sizePillView.hidden = NO;
        } else {
            self.sizePillView.hidden = YES;
        }
    } else if (showWindow) {
        NSRect winRect = NSIntersectionRect(self.hoveredWindowLocal, bounds);
        if (winRect.size.width > 4.0 && winRect.size.height > 4.0) {
            CGMutablePathRef scrimPath = CGPathCreateMutable();
            CGPathAddRect(scrimPath, NULL, bounds);
            CGPathRef hole = CGPathCreateWithRoundedRect(winRect, 8.0, 8.0, NULL);
            CGPathAddPath(scrimPath, NULL, hole);
            self.scrimLayer.path = scrimPath;
            CGPathRelease(scrimPath);

            self.selectionOuterLayer.path = hole;
            self.selectionInnerLayer.path = hole;
            self.selectionInnerLayer.fillColor = [NSColor colorWithRed:0.294 green:0.639 blue:1.0 alpha:0.12].CGColor;
            CGPathRelease(hole);

            if (self.hoveredWindowCaption.length > 0) {
                self.sizePillLabel.stringValue = self.hoveredWindowCaption;
                [self.sizePillLabel sizeToFit];
                CGFloat maxTextW = fmin(360.0, ceil(self.sizePillLabel.frame.size.width));
                CGFloat pw = maxTextW + 16.0;
                CGFloat ph = 24.0;
                self.sizePillLabel.frame = NSMakeRect(8.0, floor((ph - self.sizePillLabel.frame.size.height) * 0.5), maxTextW, ceil(self.sizePillLabel.frame.size.height));
                CGFloat px = fmax(8.0, fmin(bounds.size.width - pw - 8.0, NSMidX(winRect) - pw * 0.5));
                CGFloat py = fmax(12.0, fmin(bounds.size.height - ph - 12.0, NSMinY(winRect) + 12.0));
                self.sizePillView.frame = NSMakeRect(px, py, pw, ph);
                self.sizePillView.hidden = NO;
            } else {
                self.sizePillView.hidden = YES;
            }
        } else {
            CGPathRef full = CGPathCreateWithRect(bounds, NULL);
            self.scrimLayer.path = full;
            CGPathRelease(full);
            self.selectionOuterLayer.path = NULL;
            self.selectionInnerLayer.path = NULL;
            self.sizePillView.hidden = YES;
        }
        self.guidesLayer.path = NULL;
    } else {
        CGPathRef full = CGPathCreateWithRect(bounds, NULL);
        self.scrimLayer.path = full;
        CGPathRelease(full);
        self.selectionOuterLayer.path = NULL;
        self.selectionInnerLayer.path = NULL;
        self.sizePillView.hidden = YES;

        if (sess.showCrosshair && sess.subMode == NCAP_SUBMODE_AREA && self.hasPointer && ![self isPointOverToolbar:self.pointerLocal]) {
            CGMutablePathRef gp = CGPathCreateMutable();
            CGFloat cx = floor(self.pointerLocal.x) + 0.5;
            CGFloat cy = floor(self.pointerLocal.y) + 0.5;
            CGPathMoveToPoint(gp, NULL, 0, cy);
            CGPathAddLineToPoint(gp, NULL, bounds.size.width, cy);
            CGPathMoveToPoint(gp, NULL, cx, 0);
            CGPathAddLineToPoint(gp, NULL, cx, bounds.size.height);
            self.guidesLayer.path = gp;
            CGPathRelease(gp);
        } else {
            self.guidesLayer.path = NULL;
        }
    }

    [CATransaction commit];
}

- (NSCursor *)desiredCursorForLocalPoint:(NSPoint)localPt {
    if ([self isPointOverToolbar:localPt]) {
        return [NSCursor arrowCursor];
    }
    if (self.session.subMode == NCAP_SUBMODE_WINDOW) {
        return ncap_window_capture_cursor();
    }
    return [NSCursor crosshairCursor];
}

- (void)cursorUpdate:(NSEvent *)event {
    if (!self.session || self.session.finished) return;
    NSPoint local = [self convertPoint:event.locationInWindow fromView:nil];
    [[self desiredCursorForLocalPoint:local] set];
}

- (void)mouseEntered:(NSEvent *)event {
    (void)event;
    if (!self.session.finished && !self.isDragging) {
        [self.session updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:YES];
    }
}

- (void)mouseExited:(NSEvent *)event {
    (void)event;
    if (!self.session || self.session.finished) return;
    self.hasPointer = NO;
    self.hasHoveredWindow = NO;
    self.session.hasLastHoverMouse = NO;
    [self updateOverlayLayers];
}

- (void)mouseMoved:(NSEvent *)event {
    (void)event;
    if (!self.session.finished && !self.isDragging) {
        [self.session updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:NO];
    }
}

- (NSPoint)localPointToGlobalCg:(NSPoint)localPt {
    CGFloat localTop = self.bounds.size.height - localPt.y;
    return NSMakePoint(self.screenCgFrame.origin.x + localPt.x, self.screenCgFrame.origin.y + localTop);
}

- (void)mouseDown:(NSEvent *)event {
    NSPoint local = [self convertPoint:event.locationInWindow fromView:nil];
    if ([self isPointOverToolbar:local]) return;
    [self.session setActiveScreen:self.screenIndex];

    if (self.session.subMode == NCAP_SUBMODE_AREA) {
        self.session.spacePressed = NO;
        self.session.spaceKeyHeld = CGEventSourceKeyState(kCGEventSourceStateCombinedSessionState, kVK_Space);
        NSPoint clamped = [self clampLocalPoint:local];
        self.isDragging = YES;
        self.dragStartLocal = clamped;
        self.dragEndLocal = clamped;
        self.lastDragLocal = clamped;
        [self updateOverlayLayers];
    } else if (self.session.subMode == NCAP_SUBMODE_WINDOW) {
        [self.session updateWindowHoverAtGlobalCgPoint:[self localPointToGlobalCg:local] inView:self];
        if (self.hasHoveredWindow && self.hoveredWindowId > 0) {
            [self.session commitSelectionInView:self localRect:self.hoveredWindowLocal windowId:self.hoveredWindowId];
        }
    } else if (self.session.subMode == NCAP_SUBMODE_FULLSCREEN) {
        [self.session commitSelectionInView:self localRect:self.bounds windowId:0];
    }
}

- (void)mouseDragged:(NSEvent *)event {
    if (!self.isDragging || self.session.subMode != NCAP_SUBMODE_AREA) return;
    NSPoint raw = [self convertPoint:event.locationInWindow fromView:nil];
    NSPoint clamped = [self clampLocalPoint:raw];
    BOOL spaceStillDown = self.session.spacePressed &&
        CGEventSourceKeyState(kCGEventSourceStateCombinedSessionState, kVK_Space);
    if (self.session.spacePressed && !spaceStillDown) {
        self.session.spacePressed = NO;
        self.session.spaceKeyHeld = NO;
    }
    if (spaceStillDown) {
        CGFloat dx = clamped.x - self.lastDragLocal.x;
        CGFloat dy = clamped.y - self.lastDragLocal.y;
        CGFloat minX = fmin(self.dragStartLocal.x, self.dragEndLocal.x);
        CGFloat maxX = fmax(self.dragStartLocal.x, self.dragEndLocal.x);
        CGFloat minY = fmin(self.dragStartLocal.y, self.dragEndLocal.y);
        CGFloat maxY = fmax(self.dragStartLocal.y, self.dragEndLocal.y);
        if (minX + dx < 0.0) dx = -minX;
        if (maxX + dx > self.bounds.size.width) dx = self.bounds.size.width - maxX;
        if (minY + dy < 0.0) dy = -minY;
        if (maxY + dy > self.bounds.size.height) dy = self.bounds.size.height - maxY;
        self.dragStartLocal = NSMakePoint(self.dragStartLocal.x + dx, self.dragStartLocal.y + dy);
        self.dragEndLocal = NSMakePoint(self.dragEndLocal.x + dx, self.dragEndLocal.y + dy);
    } else {
        self.dragEndLocal = clamped;
    }
    self.lastDragLocal = clamped;
    [self updateOverlayLayers];
}

- (void)mouseUp:(NSEvent *)event {
    if (!self.isDragging || self.session.subMode != NCAP_SUBMODE_AREA) return;
    NSPoint raw = [self convertPoint:event.locationInWindow fromView:nil];
    BOOL spaceStillDown = self.session.spacePressed &&
        CGEventSourceKeyState(kCGEventSourceStateCombinedSessionState, kVK_Space);
    if (!spaceStillDown) {
        self.dragEndLocal = [self clampLocalPoint:raw];
    }
    self.session.spacePressed = NO;
    self.session.spaceKeyHeld = CGEventSourceKeyState(kCGEventSourceStateCombinedSessionState, kVK_Space);
    NSRect sel = [self normalizedDragRect];
    self.isDragging = NO;
    if (sel.size.width >= 12.0 && sel.size.height >= 12.0) {
        [self.session commitSelectionInView:self localRect:sel windowId:0];
    } else {
        self.pointerLocal = [self clampLocalPoint:raw];
        self.hasPointer = YES;
        [self.session refreshPointerHoverOnMain];
    }
}

- (void)rightMouseDown:(NSEvent *)event {
    [self.session cancel];
}

- (void)keyDown:(NSEvent *)event {
    if (event.keyCode == 53) { // Escape
        [self.session cancel];
    } else if (event.keyCode == 49 && !event.isARepeat) { // Space
        NSEventModifierFlags mods = event.modifierFlags & (NSEventModifierFlagCommand | NSEventModifierFlagControl | NSEventModifierFlagOption | NSEventModifierFlagShift);
        if (mods == 0) {
            [self.session handleSpaceKeyDown];
        }
    }
}

- (void)keyUp:(NSEvent *)event {
    if (event.keyCode == 49) {
        [self.session handleSpaceKeyUp];
    }
}

@end

static void ncap_clear_selector_view_on_main(NcapSelectorView *v) {
    if (!v) return;
    v.isDragging = NO;
    v.hasPointer = NO;
    v.hasHoveredWindow = NO;
    if (v.trackingArea) {
        [v removeTrackingArea:v.trackingArea];
        v.trackingArea = nil;
    }
    [v.layer removeAllAnimations];
    [v.backdropLayer removeAllAnimations];
    [v.scrimLayer removeAllAnimations];
    [v.guidesLayer removeAllAnimations];
    [v.selectionOuterLayer removeAllAnimations];
    [v.selectionInnerLayer removeAllAnimations];

    v.backdropLayer.contents = nil;
    v.backdropLayer.hidden = YES;
    v.scrimLayer.path = NULL;
    v.scrimLayer.fillColor = nil;
    v.scrimLayer.opacity = 0.0f;
    v.scrimLayer.hidden = YES;
    v.guidesLayer.path = NULL;
    v.guidesLayer.hidden = YES;
    v.selectionOuterLayer.path = NULL;
    v.selectionOuterLayer.hidden = YES;
    v.selectionInnerLayer.path = NULL;
    v.selectionInnerLayer.hidden = YES;
    v.sizePillView.hidden = YES;
    v.layer.hidden = YES;
    v.hidden = YES;
}

static void ncap_force_dismiss_selector_panels_on_main(
    NSArray<NcapSelectorPanel *> *extraPanels,
    NSArray<NcapSelectorView *> *extraViews,
    BOOL deferClose
) {
    NSMutableArray<NcapSelectorPanel *> *panelsToClose = [NSMutableArray array];
    for (NcapSelectorPanel *p in extraPanels) {
        if (p && ![panelsToClose containsObject:p]) {
            [panelsToClose addObject:p];
        }
    }
    for (NSWindow *win in [NSApp windows]) {
        if ([win isKindOfClass:[NcapSelectorPanel class]]) {
            NcapSelectorPanel *sp = (NcapSelectorPanel *)win;
            if (![panelsToClose containsObject:sp]) {
                [panelsToClose addObject:sp];
            }
        }
    }

    NSMutableArray<NcapSelectorView *> *viewsToClear = [NSMutableArray array];
    for (NcapSelectorView *v in extraViews) {
        if (v && ![viewsToClear containsObject:v]) {
            [viewsToClear addObject:v];
        }
    }
    for (NcapSelectorPanel *p in panelsToClose) {
        if ([p.contentView isKindOfClass:[NcapSelectorView class]]) {
            NcapSelectorView *cv = (NcapSelectorView *)p.contentView;
            if (![viewsToClear containsObject:cv]) {
                [viewsToClear addObject:cv];
            }
        }
    }

    if (panelsToClose.count == 0 && viewsToClear.count == 0) {
        return;
    }

    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    for (NcapSelectorView *v in viewsToClear) {
        ncap_clear_selector_view_on_main(v);
    }
    for (NcapSelectorPanel *p in panelsToClose) {
        p.ignoresMouseEvents = YES;
        p.alphaValue = 0.0;
        p.floatingPanel = NO;
        p.hidesOnDeactivate = YES;
        p.level = NSNormalWindowLevel;
        p.collectionBehavior = NSWindowCollectionBehaviorTransient;
        [p setFrame:NSMakeRect(-10000.0, -10000.0, 1.0, 1.0) display:NO];
        [p orderOut:nil];
    }
    [CATransaction commit];
    [CATransaction flush];

    if (deferClose) {
        ncap_post_appkit_wakeup_on_main();
        dispatch_async(dispatch_get_main_queue(), ^{
            for (NcapSelectorPanel *p in panelsToClose) {
                p.ignoresMouseEvents = YES;
                p.alphaValue = 0.0;
                [p orderOut:nil];
                p.contentView = nil;
                [p close];
            }
            [CATransaction flush];
            ncap_post_appkit_wakeup_on_main();
        });
    } else {
        for (NcapSelectorPanel *p in panelsToClose) {
            p.contentView = nil;
            [p close];
        }
        [CATransaction flush];
        ncap_post_appkit_wakeup_on_main();
    }
}

@implementation NcapSelectorSession

- (instancetype)init {
    self = [super init];
    if (self) {
        _panels = [NSMutableArray array];
        _views = [NSMutableArray array];
        _excludedWindowNumbers = [NSMutableSet set];
    }
    return self;
}

- (void)dealloc {
    if (_screenParamsObserver) {
        [[NSNotificationCenter defaultCenter] removeObserver:_screenParamsObserver];
        _screenParamsObserver = nil;
    }
}

- (void)teardownUiOnMain {
    if (self.screenParamsObserver) {
        [[NSNotificationCenter defaultCenter] removeObserver:self.screenParamsObserver];
        self.screenParamsObserver = nil;
    }
    if (self.hoverTimer) {
        [self.hoverTimer invalidate];
        self.hoverTimer = nil;
    }
    if (self.mouseMovedGlobalMonitor) {
        [NSEvent removeMonitor:self.mouseMovedGlobalMonitor];
        self.mouseMovedGlobalMonitor = nil;
    }
    if (self.mouseMovedLocalMonitor) {
        [NSEvent removeMonitor:self.mouseMovedLocalMonitor];
        self.mouseMovedLocalMonitor = nil;
    }
    if (self.spaceHotKeyRef) {
        UnregisterEventHotKey(self.spaceHotKeyRef);
        self.spaceHotKeyRef = NULL;
    }
    if (self.spaceEventHandlerRef) {
        RemoveEventHandler(self.spaceEventHandlerRef);
        self.spaceEventHandlerRef = NULL;
    }
    if (self.keyDownMonitor) {
        [NSEvent removeMonitor:self.keyDownMonitor];
        self.keyDownMonitor = nil;
    }
    if (self.keyUpMonitor) {
        [NSEvent removeMonitor:self.keyUpMonitor];
        self.keyUpMonitor = nil;
    }
    if (self.toolbarView) {
        [self.toolbarView removeFromSuperview];
        self.toolbarView = nil;
    }
    NSArray<NcapSelectorPanel *> *panelsCopy = [self.panels copy];
    NSArray<NcapSelectorView *> *viewsCopy = [self.views copy];
    [self.panels removeAllObjects];
    [self.views removeAllObjects];

    ncap_force_dismiss_selector_panels_on_main(panelsCopy, viewsCopy, YES);

    [[NSCursor arrowCursor] set];
    if (gActiveSelectorSession == self) {
        gActiveSelectorSession = nil;
    }
    if (gActiveSelectorSession == nil && gPendingSelectorCb == NULL) {
        ncap_remove_selector_escape_hotkey_on_main();
    }
}

- (BOOL)supportsWindowMode {
    return self.purpose == NCAP_PURPOSE_SCREENSHOT || self.purpose == NCAP_PURPOSE_VIDEO;
}

- (BOOL)isAnyViewDragging {
    for (NcapSelectorView *v in self.views) {
        if (v.isDragging) return YES;
    }
    return NO;
}

- (void)handleSpaceKeyDown {
    if (self.finished || self.spaceKeyHeld) return;
    self.spaceKeyHeld = YES;
    if ([self isAnyViewDragging]) {
        self.spacePressed = YES;
        return;
    }
    if ([self supportsWindowMode]) {
        int32_t nextMode = (self.subMode == NCAP_SUBMODE_WINDOW) ? NCAP_SUBMODE_AREA : NCAP_SUBMODE_WINDOW;
        [self setSubModeAndRefresh:nextMode];
    }
}

- (void)handleSpaceKeyUp {
    self.spaceKeyHeld = NO;
    self.spacePressed = NO;
}

- (void)updatePointerHoverForGlobalMouseOnMain:(NSPoint)mouse force:(BOOL)force {
    if (self.finished || [self isAnyViewDragging]) return;
    if (!force && self.hasLastHoverMouse &&
        fabs(mouse.x - self.lastHoverMouse.x) < 0.25 &&
        fabs(mouse.y - self.lastHoverMouse.y) < 0.25) {
        return;
    }
    self.lastHoverMouse = mouse;
    self.hasLastHoverMouse = YES;

    if (self.spaceKeyHeld &&
        !CGEventSourceKeyState(kCGEventSourceStateCombinedSessionState, kVK_Space)) {
        self.spaceKeyHeld = NO;
        self.spacePressed = NO;
    }

    NSScreen *primary = [NSScreen screens].firstObject;
    CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
    NSPoint globalCg = NSMakePoint(mouse.x, primaryH - mouse.y);
    for (NSUInteger i = 0; i < self.panels.count && i < self.views.count; i++) {
        NcapSelectorPanel *p = self.panels[i];
        NcapSelectorView *v = self.views[i];
        BOOL inside = NSPointInRect(mouse, p.frame);
        if (inside) {
            NSPoint local = NSMakePoint(mouse.x - p.frame.origin.x, mouse.y - p.frame.origin.y);
            v.hasPointer = YES;
            v.pointerLocal = local;
            [self setActiveScreen:i];
            if (self.subMode == NCAP_SUBMODE_WINDOW && ![v isPointOverToolbar:local]) {
                [self updateWindowHoverAtGlobalCgPoint:globalCg inView:v];
            } else {
                v.hasHoveredWindow = NO;
            }
            [[v desiredCursorForLocalPoint:local] set];
            [v updateOverlayLayers];
        } else if (v.hasPointer || v.hasHoveredWindow) {
            v.hasPointer = NO;
            v.hasHoveredWindow = NO;
            [v updateOverlayLayers];
        }
    }
}

- (void)refreshPointerHoverOnMain {
    if (self.finished) return;
    self.hasLastHoverMouse = NO;
    [self updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:YES];
    for (NSUInteger i = 0; i < self.panels.count && i < self.views.count; i++) {
        [self.panels[i] invalidateCursorRectsForView:self.views[i]];
    }
    if (self.toolbarView && self.toolbarView.window) {
        [self.toolbarView.window invalidateCursorRectsForView:self.toolbarView];
    }
}

- (void)setSubModeAndRefresh:(int32_t)newSubMode {
    if (self.finished) return;
    self.subMode = newSubMode;
    if (newSubMode == NCAP_SUBMODE_WINDOW) {
        [self ensureWindowListLoaded];
    }
    if (self.toolbarView) {
        [self.toolbarView rebuild];
        NSUInteger idx = self.activeScreenIndex < self.views.count ? self.activeScreenIndex : 0;
        if (idx < self.views.count) {
            NcapSelectorView *v = self.views[idx];
            CGFloat x = floor((v.bounds.size.width - self.toolbarView.frame.size.width) * 0.5);
            CGFloat y = v.bounds.size.height - v.topBarInset - self.toolbarView.frame.size.height;
            self.toolbarView.frame = NSMakeRect(x, fmax(16.0, y), self.toolbarView.frame.size.width, self.toolbarView.frame.size.height);
        }
    }
    [self refreshPointerHoverOnMain];
}

- (void)setActiveScreen:(NSUInteger)index {
    if (index >= self.views.count) return;
    if (self.activeScreenIndex == index && self.toolbarView.superview == self.views[index]) return;
    self.activeScreenIndex = index;
    NcapSelectorView *targetView = self.views[index];
    NcapSelectorToolbarView *tb = self.toolbarView;
    NcapSelectorView *oldView = (tb && [tb.superview isKindOfClass:[NcapSelectorView class]])
        ? (NcapSelectorView *)tb.superview
        : nil;
    if (tb && targetView) {
        [tb removeFromSuperview];
        [targetView addSubview:tb];
        CGFloat x = floor((targetView.bounds.size.width - tb.frame.size.width) * 0.5);
        CGFloat y = targetView.bounds.size.height - targetView.topBarInset - tb.frame.size.height;
        tb.frame = NSMakeRect(x, fmax(16.0, y), tb.frame.size.width, tb.frame.size.height);
        if (oldView && oldView != targetView && oldView.window) {
            [oldView.window invalidateCursorRectsForView:oldView];
        }
        if (targetView.window) {
            [targetView.window invalidateCursorRectsForView:targetView];
            [targetView.window invalidateCursorRectsForView:tb];
        }
    }
    if (ncap_is_app_frontmost() != 0 && index < self.panels.count && targetView) {
        NcapSelectorPanel *targetPanel = self.panels[index];
        [targetPanel makeKeyWindow];
        [targetPanel makeFirstResponder:targetView];
    }
}

- (void)ensureWindowListLoaded {
    if (self.cachedWindowInfos) return;
    CFArrayRef list = CGWindowListCopyWindowInfo(
        kCGWindowListOptionOnScreenOnly | kCGWindowListExcludeDesktopElements,
        kCGNullWindowID
    );
    NSMutableArray<NSDictionary *> *filtered = [NSMutableArray array];
    if (list) {
        pid_t selfPid = [NSProcessInfo processInfo].processIdentifier;
        NSSet<NSNumber *> *captureOverlayNums = ncap_collect_capture_overlay_window_numbers_on_main(nil);
        NSArray *arr = (__bridge_transfer NSArray *)list;
        for (NSDictionary *info in arr) {
            NSNumber *wid = info[(id)kCGWindowNumber];
            if (!wid || [self.excludedWindowNumbers containsObject:wid] || [captureOverlayNums containsObject:wid]) continue;
            pid_t ownerPid = [info[(id)kCGWindowOwnerPID] intValue];
            NSString *winName = info[(id)kCGWindowName] ?: @"";
            if (ownerPid == selfPid && ncap_is_capture_window_title(winName)) continue;
            NSInteger layer = [info[(id)kCGWindowLayer] integerValue];
            if (layer != 0 && layer != 3 && layer != 8) continue;
            NSNumber *sharingNum = info[(id)kCGWindowSharingState];
            if (sharingNum && sharingNum.integerValue == kCGWindowSharingNone) continue;
            NSNumber *alphaNum = info[(id)kCGWindowAlpha];
            if (alphaNum && alphaNum.doubleValue <= 0.01) continue;
            NSString *owner = info[(id)kCGWindowOwnerName] ?: @"";
            if ([owner isEqualToString:@"Window Server"]) continue;
            if (layer != 0 && winName.length == 0) continue;
            NSDictionary *boundsDict = info[(id)kCGWindowBounds];
            CGRect rect = CGRectZero;
            if (!CGRectMakeWithDictionaryRepresentation((__bridge CFDictionaryRef)boundsDict, &rect)) continue;
            if (rect.size.width < 40.0 || rect.size.height < 40.0) continue;
            [filtered addObject:info];
        }
    }
    self.cachedWindowInfos = filtered;
}

- (void)updateWindowHoverAtGlobalCgPoint:(NSPoint)globalPt inView:(NcapSelectorView *)view {
    [self ensureWindowListLoaded];
    BOOL found = NO;
    NSRect localFound = NSZeroRect;
    uint32_t foundWid = 0;
    NSString *foundCaption = @"";

    for (NSDictionary *info in self.cachedWindowInfos) {
        NSDictionary *boundsDict = info[(id)kCGWindowBounds];
        CGRect rect = CGRectZero;
        if (!CGRectMakeWithDictionaryRepresentation((__bridge CFDictionaryRef)boundsDict, &rect)) continue;
        if (CGRectContainsPoint(rect, CGPointMake(globalPt.x, globalPt.y))) {
            found = YES;
            foundWid = [info[(id)kCGWindowNumber] unsignedIntValue];
            CGFloat localX = rect.origin.x - view.screenCgFrame.origin.x;
            CGFloat localTop = rect.origin.y - view.screenCgFrame.origin.y;
            CGFloat localY = view.bounds.size.height - (localTop + rect.size.height);
            localFound = NSMakeRect(localX, localY, rect.size.width, rect.size.height);
            NSString *owner = info[(id)kCGWindowOwnerName] ?: @"";
            NSString *title = info[(id)kCGWindowName] ?: @"";
            if (owner.length > 0 && title.length > 0) {
                foundCaption = [NSString stringWithFormat:@"%@ — %@", owner, title];
            } else {
                foundCaption = owner.length > 0 ? owner : title;
            }
            break;
        }
    }

    view.hasHoveredWindow = found;
    view.hoveredWindowLocal = localFound;
    view.hoveredWindowId = foundWid;
    view.hoveredWindowCaption = foundCaption;
}

- (void)handleChipAction:(NcapChipAction)action {
    if (self.finished) return;
    switch (action) {
        case NcapChipModeArea:
            [self setSubModeAndRefresh:NCAP_SUBMODE_AREA];
            return;
        case NcapChipModeWindow:
            [self setSubModeAndRefresh:NCAP_SUBMODE_WINDOW];
            return;
        case NcapChipModeFullscreen: {
            self.subMode = NCAP_SUBMODE_FULLSCREEN;
            NSUInteger idx = self.activeScreenIndex < self.views.count ? self.activeScreenIndex : 0;
            if (idx < self.views.count) {
                NcapSelectorView *v = self.views[idx];
                [self commitSelectionInView:v localRect:v.bounds windowId:0];
            }
            return;
        }
        case NcapChipFormatMp4:
            self.videoFormat = 0;
            break;
        case NcapChipFormatGif:
            self.videoFormat = 1;
            break;
        case NcapChipAudioNone:
            self.audioSource = 0;
            break;
        case NcapChipAudioMic:
            self.audioSource = 1;
            break;
        case NcapChipAudioSys:
            self.audioSource = 2;
            break;
        case NcapChipAudioBoth:
            self.audioSource = 3;
            break;
        case NcapChipCancel:
            [self cancel];
            return;
    }
    if (self.toolbarView) {
        [self.toolbarView rebuild];
        NSUInteger idx = self.activeScreenIndex < self.views.count ? self.activeScreenIndex : 0;
        if (idx < self.views.count) {
            NcapSelectorView *v = self.views[idx];
            CGFloat x = floor((v.bounds.size.width - self.toolbarView.frame.size.width) * 0.5);
            CGFloat y = v.bounds.size.height - v.topBarInset - self.toolbarView.frame.size.height;
            self.toolbarView.frame = NSMakeRect(x, fmax(16.0, y), self.toolbarView.frame.size.width, self.toolbarView.frame.size.height);
        }
    }
    [self refreshPointerHoverOnMain];
}

- (void)cancel {
    if (self.finished) return;
    self.finished = YES;
    if (gNextSelectorToken == self.token) {
        ++gNextSelectorToken;
    }
    ncap_selector_result_cb cb = self.callback;
    [self teardownUiOnMain];
    if (cb) {
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH, 0), ^{
            cb(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, NULL, 0, 0, 0, NULL, NULL);
        });
    }
}

- (void)commitSelectionInView:(NcapSelectorView *)view
                    localRect:(NSRect)localRect
                     windowId:(uint32_t)windowId {
    if (self.finished) return;
    self.finished = YES;
    if (gNextSelectorToken == self.token) {
        ++gNextSelectorToken;
    }

    CGRect screenCgFrame = view.screenCgFrame;
    CGFloat viewW = fmax(1.0, view.bounds.size.width);
    CGFloat viewH = fmax(1.0, view.bounds.size.height);
    CGFloat localTop = viewH - NSMaxY(localRect);
    CGRect globalCgRect = CGRectMake(
        screenCgFrame.origin.x + localRect.origin.x,
        screenCgFrame.origin.y + localTop,
        fmax(1.0, localRect.size.width),
        fmax(1.0, localRect.size.height)
    );

    CGImageRef retainedFrozen = view.frozenImage ? CGImageRetain(view.frozenImage) : NULL;
    NSSet<NSNumber *> *excludedWinNums = [self.excludedWindowNumbers copy];
    int32_t purpose = self.purpose;
    int32_t videoFormat = self.videoFormat;
    int32_t audioSource = self.audioSource;
    ncap_selector_result_cb cb = self.callback;

    [self teardownUiOnMain];

    if (purpose == NCAP_PURPOSE_SCROLL_MANUAL || purpose == NCAP_PURPOSE_VIDEO) {
        if (retainedFrozen) CGImageRelease(retainedFrozen);
        if (cb) {
            dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
                cb(1,
                   globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                   windowId,
                   videoFormat,
                   audioSource,
                   screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                   NULL, 0, 0, 0, NULL, NULL);
            });
        }
        return;
    }

    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        @autoreleasepool {
            CGImageRef cropped = NULL;
            NSError *capErr = nil;
            if (windowId > 0) {
                cropped = ncap_capture_window_cgimage_sync(windowId, &capErr);
            }
            if (!cropped && retainedFrozen) {
                size_t imgW = CGImageGetWidth(retainedFrozen);
                size_t imgH = CGImageGetHeight(retainedFrozen);
                if (imgW > 0 && imgH > 0) {
                    double scaleX = (double)imgW / (double)viewW;
                    double scaleY = (double)imgH / (double)viewH;
                    long px = llround(localRect.origin.x * scaleX);
                    long py = llround(localTop * scaleY);
                    long pr = llround((localRect.origin.x + localRect.size.width) * scaleX);
                    long pb = llround((localTop + localRect.size.height) * scaleY);
                    if (px < 0) px = 0;
                    if (px >= (long)imgW) px = (long)imgW - 1;
                    if (py < 0) py = 0;
                    if (py >= (long)imgH) py = (long)imgH - 1;
                    if (pr <= px) pr = px + 1;
                    if (pr > (long)imgW) pr = (long)imgW;
                    if (pb <= py) pb = py + 1;
                    if (pb > (long)imgH) pb = (long)imgH;
                    CGRect pxRect = CGRectMake((CGFloat)px, (CGFloat)py, (CGFloat)(pr - px), (CGFloat)(pb - py));
                    cropped = CGImageCreateWithImageInRect(retainedFrozen, pxRect);
                }
            } else if (!cropped) {
                if (!ncap_sck_screenshot_available()) {
                    [NSThread sleepForTimeInterval:0.05];
                }
                cropped = ncap_capture_rect_cgimage_sync(globalCgRect, YES, excludedWinNums, NO, &capErr);
            }

            if (retainedFrozen) {
                CGImageRelease(retainedFrozen);
            }

            if (!cropped) {
                if (cb) {
                    const char *errMsg = (capErr && capErr.localizedDescription.length > 0 && capErr.localizedDescription.UTF8String)
                        ? capErr.localizedDescription.UTF8String
                        : "Screen capture returned null image";
                    cb(-1,
                       globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                       windowId, videoFormat, audioSource,
                       screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                       NULL, 0, 0, 0, NULL, errMsg);
                }
                return;
            }

            if (purpose == NCAP_PURPOSE_OCR) {
                __block atomic_int ocrFinished = 0;
                __block NSPanel *progressPanel = nil;
                uint64_t hudGen = atomic_load(&gOcrHudGen);
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(180 * NSEC_PER_MSEC)), dispatch_get_main_queue(), ^{
                    if (atomic_load(&ocrFinished) != 0 || atomic_load(&gOcrHudGen) != hudGen) return;
                    CGFloat pw = 216.0;
                    CGFloat ph = 34.0;
                    CGFloat cx = screenCgFrame.origin.x + (screenCgFrame.size.width - pw) * 0.5;
                    NSScreen *primary = [NSScreen screens].firstObject;
                    CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
                    CGFloat bottomScreenY = primaryH - (screenCgFrame.origin.y + screenCgFrame.size.height);
                    CGFloat py = bottomScreenY + 48.0;

                    NSPanel *hud = [[NSPanel alloc] initWithContentRect:NSMakeRect(cx, py, pw, ph)
                                                              styleMask:(NSWindowStyleMaskBorderless | NSWindowStyleMaskNonactivatingPanel)
                                                                backing:NSBackingStoreBuffered
                                                                  defer:NO];
                    hud.title = @"Noteelus OCR Progress";
                    hud.releasedWhenClosed = NO;
                    hud.floatingPanel = YES;
                    // Set level AFTER floatingPanel = YES because AppKit resets level to NSFloatingWindowLevel.
                    hud.level = ncap_screen_overlay_window_level();
                    hud.opaque = NO;
                    hud.backgroundColor = [NSColor clearColor];
                    hud.hasShadow = YES;
                    hud.hidesOnDeactivate = NO;
                    hud.animationBehavior = NSWindowAnimationBehaviorNone;
                    hud.collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces | NSWindowCollectionBehaviorFullScreenAuxiliary | NSWindowCollectionBehaviorTransient;

                    NSVisualEffectView *vev = [[NSVisualEffectView alloc] initWithFrame:NSMakeRect(0, 0, pw, ph)];
                    vev.appearance = [NSAppearance appearanceNamed:NSAppearanceNameVibrantDark];
                    vev.material = NSVisualEffectMaterialHUDWindow;
                    vev.blendingMode = NSVisualEffectBlendingModeBehindWindow;
                    vev.state = NSVisualEffectStateActive;
                    vev.wantsLayer = YES;
                    vev.layer.cornerRadius = 10.0;
                    vev.layer.masksToBounds = YES;
                    vev.layer.borderWidth = 0.75;
                    vev.layer.borderColor = [NSColor colorWithWhite:1.0 alpha:0.16].CGColor;

                    NSTextField *lbl = [NSTextField labelWithString:@"Reconnaissance du texte…"];
                    lbl.font = [NSFont systemFontOfSize:12.0 weight:NSFontWeightMedium];
                    lbl.textColor = [NSColor whiteColor];
                    lbl.alignment = NSTextAlignmentCenter;
                    [lbl sizeToFit];
                    lbl.frame = NSMakeRect(0, floor((ph - lbl.frame.size.height) * 0.5), pw, ceil(lbl.frame.size.height));
                    [vev addSubview:lbl];
                    hud.contentView = vev;
                    [hud orderFrontRegardless];
                    progressPanel = hud;
                    gActiveOcrProgressHud = hud;
                });

                NSError *ocrErr = nil;
                NSString *text = ncap_perform_ocr_on_cgimage(cropped, &ocrErr);
                CGImageRelease(cropped);
                atomic_store(&ocrFinished, 1);

                dispatch_async(dispatch_get_main_queue(), ^{
                    if (progressPanel) {
                        if (gActiveOcrProgressHud == progressPanel) {
                            gActiveOcrProgressHud = nil;
                        }
                        progressPanel.ignoresMouseEvents = YES;
                        progressPanel.alphaValue = 0.0;
                        progressPanel.floatingPanel = NO;
                        progressPanel.level = NSNormalWindowLevel;
                        [progressPanel orderOut:nil];
                        progressPanel.contentView = nil;
                        [progressPanel close];
                        progressPanel = nil;
                    }
                    if (gActiveSelectorSession == nil) {
                        ncap_force_dismiss_selector_panels_on_main(nil, nil, NO);
                    }
                    [CATransaction flush];
                    ncap_post_appkit_wakeup_on_main();
                });

                if (cb) {
                    if (!text) {
                        const char *errMsg = ocrErr ? (ocrErr.localizedDescription.UTF8String ?: "OCR failed") : "OCR failed";
                        cb(-1,
                           globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                           windowId, videoFormat, audioSource,
                           screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                           NULL, 0, 0, 0, NULL, errMsg);
                    } else {
                        cb(1,
                           globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                           windowId, videoFormat, audioSource,
                           screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                           NULL, 0, 0, 0, text.UTF8String ?: "", NULL);
                    }
                }
                return;
            }

            // SCREENSHOT / WEBCLIP_EASEL
            int32_t iw = (int32_t)CGImageGetWidth(cropped);
            int32_t ih = (int32_t)CGImageGetHeight(cropped);
            NSData *pngData = ncap_encode_cgimage_png_data(cropped);
            CGImageRelease(cropped);
            if (!pngData || pngData.length == 0 || pngData.length > (NSUInteger)INT32_MAX) {
                if (cb) {
                    cb(-1,
                       globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                       windowId, videoFormat, audioSource,
                       screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                       NULL, 0, 0, 0, NULL, "Failed to encode screenshot PNG");
                }
                return;
            }

            if (cb) {
                cb(1,
                   globalCgRect.origin.x, globalCgRect.origin.y, globalCgRect.size.width, globalCgRect.size.height,
                   windowId, videoFormat, audioSource,
                   screenCgFrame.origin.x, screenCgFrame.origin.y, screenCgFrame.size.width, screenCgFrame.size.height,
                   (const uint8_t *)pngData.bytes, (int32_t)pngData.length, iw, ih, NULL, NULL);
            }
        }
    });
}

@end

static void ncap_show_selector_panels_on_main(
    uint64_t token,
    int32_t purpose,
    int32_t showCrosshair,
    int32_t initialVideoFormat,
    int32_t initialAudioSource,
    ncap_selector_result_cb cb,
    NSDictionary<NSNumber *, id> *frozenByDisplayId
) {
    if (gNextSelectorToken != token) {
        return;
    }
    if (gPendingSelectorCb == cb) {
        gPendingSelectorCb = NULL;
    }
    if (gActiveSelectorSession) {
        [gActiveSelectorSession cancel];
    }
    ncap_install_selector_escape_hotkey_on_main();

    NSArray<NSScreen *> *screens = [NSScreen screens];
    if (screens.count == 0) {
        ncap_remove_selector_escape_hotkey_on_main();
        if (cb) {
            dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH, 0), ^{
                cb(-1, 0, 0, 0, 0, 0, initialVideoFormat, initialAudioSource, 0, 0, 0, 0, NULL, 0, 0, 0, NULL, "No display available");
            });
        }
        return;
    }

    NSPoint mouse = [NSEvent mouseLocation];
    NSUInteger activeIdx = 0;
    for (NSUInteger i = 0; i < screens.count; i++) {
        if (NSPointInRect(mouse, screens[i].frame)) {
            activeIdx = i;
            break;
        }
    }

    NcapSelectorSession *sess = [NcapSelectorSession new];
    sess.token = token;
    sess.purpose = purpose;
    sess.subMode = NCAP_SUBMODE_AREA;
    sess.showCrosshair = (showCrosshair != 0);
    sess.videoFormat = initialVideoFormat;
    sess.audioSource = initialAudioSource;
    sess.callback = cb;
    sess.activeScreenIndex = activeIdx;
    gActiveSelectorSession = sess;

    NSWindowCollectionBehavior behavior =
        NSWindowCollectionBehaviorCanJoinAllSpaces |
        NSWindowCollectionBehaviorFullScreenAuxiliary |
        NSWindowCollectionBehaviorStationary |
        NSWindowCollectionBehaviorIgnoresCycle;

    NSInteger overlayLevel = ncap_screen_overlay_window_level();
    for (NSUInteger i = 0; i < screens.count; i++) {
        NSScreen *scr = screens[i];
        NSRect frame = scr.frame;
        CGRect cgFrame = ncap_screen_to_cg_rect(scr);
        CGFloat menuInset = frame.size.height - (scr.visibleFrame.size.height + (scr.visibleFrame.origin.y - frame.origin.y));
        CGFloat topInset = fmax(menuInset + 12.0, 48.0);
        CGFloat backingScale = (scr.backingScaleFactor > 0.0) ? scr.backingScaleFactor : 2.0;
        NSNumber *screenNum = scr.deviceDescription[@"NSScreenNumber"];
        CGDirectDisplayID dispId = screenNum ? (CGDirectDisplayID)screenNum.unsignedIntValue : CGMainDisplayID();
        id imgObj = frozenByDisplayId[@(dispId)];
        CGImageRef frozenImg = (imgObj && imgObj != [NSNull null]) ? (__bridge CGImageRef)imgObj : NULL;

        NcapSelectorPanel *panel = [[NcapSelectorPanel alloc] initWithContentRect:frame
                                                                        styleMask:(NSWindowStyleMaskBorderless | NSWindowStyleMaskNonactivatingPanel)
                                                                          backing:NSBackingStoreBuffered
                                                                            defer:NO];
        panel.releasedWhenClosed = NO;
        panel.floatingPanel = YES;
        // Set level AFTER floatingPanel = YES because AppKit resets panel.level to NSFloatingWindowLevel (3).
        panel.level = overlayLevel;
        panel.hidesOnDeactivate = NO;
        panel.worksWhenModal = YES;
        panel.backgroundColor = [NSColor clearColor];
        panel.opaque = NO;
        panel.hasShadow = NO;
        panel.acceptsMouseMovedEvents = YES;
        panel.becomesKeyOnlyIfNeeded = NO;
        panel.animationBehavior = NSWindowAnimationBehaviorNone;
        panel.collectionBehavior = behavior;

        NcapSelectorView *view = [[NcapSelectorView alloc] initWithFrame:NSMakeRect(0, 0, frame.size.width, frame.size.height)
                                                                 session:sess
                                                             screenIndex:i
                                                           screenCgFrame:cgFrame
                                                             topBarInset:topInset
                                                            backingScale:backingScale
                                                             frozenImage:frozenImg];
        panel.contentView = view;
        [panel setFrame:frame display:YES];
        [sess.panels addObject:panel];
        [sess.views addObject:view];
        [sess.excludedWindowNumbers addObject:@(panel.windowNumber)];
    }

    NcapSelectorToolbarView *tb = [[NcapSelectorToolbarView alloc] initWithSession:sess];
    sess.toolbarView = tb;
    [sess setActiveScreen:activeIdx];

    BOOL appFrontmost = (ncap_is_app_frontmost() != 0);
    for (NSUInteger i = 0; i < sess.panels.count; i++) {
        NcapSelectorPanel *p = sess.panels[i];
        NcapSelectorView *v = sess.views[i];
        [p orderFrontRegardless];
        if (appFrontmost && i == activeIdx) {
            [p makeKeyWindow];
            [p makeFirstResponder:v];
        }
        [v animateScrimIn];
    }
    [sess refreshPointerHoverOnMain];

    __weak NcapSelectorSession *weakSess = sess;
    sess.mouseMovedGlobalMonitor = [NSEvent addGlobalMonitorForEventsMatchingMask:NSEventMaskMouseMoved handler:^(__unused NSEvent *ev) {
        NcapSelectorSession *s = weakSess;
        if (!s || s.finished || [s isAnyViewDragging]) return;
        [s updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:NO];
    }];
    sess.mouseMovedLocalMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskMouseMoved handler:^NSEvent *(NSEvent *ev) {
        NcapSelectorSession *s = weakSess;
        if (s && !s.finished && ![s isAnyViewDragging]) {
            [s updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:NO];
        }
        return ev;
    }];
    NSTimer *hoverTimer = [NSTimer timerWithTimeInterval:0.03 repeats:YES block:^(NSTimer *timer) {
        NcapSelectorSession *s = weakSess;
        if (!s || s.finished) {
            [timer invalidate];
            return;
        }
        if (![s isAnyViewDragging]) {
            [s updatePointerHoverForGlobalMouseOnMain:[NSEvent mouseLocation] force:NO];
        }
    }];
    [[NSRunLoop mainRunLoop] addTimer:hoverTimer forMode:NSRunLoopCommonModes];
    sess.hoverTimer = hoverTimer;

    EventTargetRef appTarget = GetApplicationEventTarget();
    if (appTarget) {
        EventTypeSpec spaceSpecs[2] = {
            { kEventClassKeyboard, kEventHotKeyPressed },
            { kEventClassKeyboard, kEventHotKeyReleased },
        };
        EventHandlerRef handlerRef = NULL;
        if (InstallEventHandler(appTarget, ncap_selector_space_hotkey_handler, 2, spaceSpecs, NULL, &handlerRef) == noErr) {
            EventHotKeyID hkId = { 'NTLS', 1 };
            EventHotKeyRef hkRef = NULL;
            if (RegisterEventHotKey(kVK_Space, 0, hkId, appTarget, 0, &hkRef) == noErr) {
                sess.spaceEventHandlerRef = handlerRef;
                sess.spaceHotKeyRef = hkRef;
            } else {
                RemoveEventHandler(handlerRef);
            }
        }
    }

    sess.keyDownMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskKeyDown handler:^NSEvent *(NSEvent *ev) {
        NcapSelectorSession *s = weakSess;
        if (!s || s.finished) return ev;
        if (ev.keyCode == 53) { // Escape
            [s cancel];
            return nil;
        }
        if (ev.keyCode == 49) { // Space
            NSEventModifierFlags mods = ev.modifierFlags & (NSEventModifierFlagCommand | NSEventModifierFlagControl | NSEventModifierFlagOption | NSEventModifierFlagShift);
            if (mods == 0) {
                if (!ev.isARepeat) {
                    [s handleSpaceKeyDown];
                }
                return nil;
            }
        }
        return ev;
    }];
    sess.keyUpMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskKeyUp handler:^NSEvent *(NSEvent *ev) {
        NcapSelectorSession *s = weakSess;
        if (!s || s.finished) return ev;
        if (ev.keyCode == 49) {
            [s handleSpaceKeyUp];
            return nil;
        }
        return ev;
    }];

    sess.screenParamsObserver = [[NSNotificationCenter defaultCenter]
        addObserverForName:NSApplicationDidChangeScreenParametersNotification
                    object:nil
                     queue:[NSOperationQueue mainQueue]
                usingBlock:^(__unused NSNotification *note) {
        ncap_sc_invalidate_display_cache();
        NcapSelectorSession *s = weakSess;
        if (s && !s.finished) {
            [s cancel];
        }
    }];
}

static void ncap_present_selector_on_main(
    uint64_t token,
    int32_t purpose,
    int32_t freezeScreen,
    int32_t showCrosshair,
    int32_t initialVideoFormat,
    int32_t initialAudioSource,
    NSSet<NSNumber *> *excludedWindowNumbers,
    ncap_selector_result_cb cb
) {
    if (gNextSelectorToken != token) {
        return;
    }

    NSArray<NSScreen *> *screens = [NSScreen screens];
    if (screens.count == 0) {
        if (gPendingSelectorCb == cb) {
            gPendingSelectorCb = NULL;
        }
        ncap_remove_selector_escape_hotkey_on_main();
        if (cb) {
            dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH, 0), ^{
                cb(-1, 0, 0, 0, 0, 0, initialVideoFormat, initialAudioSource, 0, 0, 0, 0, NULL, 0, 0, 0, NULL, "No display available");
            });
        }
        return;
    }

    if (!freezeScreen) {
        ncap_show_selector_panels_on_main(token, purpose, showCrosshair, initialVideoFormat, initialAudioSource, cb, @{});
        return;
    }

    NSPoint mouse = [NSEvent mouseLocation];
    NSUInteger activeIdx = 0;
    for (NSUInteger i = 0; i < screens.count; i++) {
        if (NSPointInRect(mouse, screens[i].frame)) {
            activeIdx = i;
            break;
        }
    }

    // Build pointer-first screen specs on main thread, then capture asynchronously off-main
    // so slow/stalled ScreenCaptureKit/replayd calls can never block AppKit or AWT.
    NSMutableArray<NSNumber *> *order = [NSMutableArray arrayWithCapacity:screens.count];
    [order addObject:@(activeIdx)];
    for (NSUInteger i = 0; i < screens.count; i++) {
        if (i != activeIdx) [order addObject:@(i)];
    }
    NSMutableArray<NSDictionary *> *screenSpecs = [NSMutableArray arrayWithCapacity:screens.count];
    for (NSNumber *idxNum in order) {
        NSScreen *scr = screens[idxNum.unsignedIntegerValue];
        NSNumber *screenNum = scr.deviceDescription[@"NSScreenNumber"];
        CGDirectDisplayID dispId = screenNum ? (CGDirectDisplayID)screenNum.unsignedIntValue : CGMainDisplayID();
        CGRect cgFrame = ncap_screen_to_cg_rect(scr);
        CGFloat scale = scr.backingScaleFactor > 0.0 ? scr.backingScaleFactor : 2.0;
        [screenSpecs addObject:@{
            @"displayID": @(dispId),
            @"scale": @(scale),
            @"x": @(cgFrame.origin.x),
            @"y": @(cgFrame.origin.y),
            @"w": @(cgFrame.size.width),
            @"h": @(cgFrame.size.height),
        }];
    }

    ncap_capture_screens_async(screenSpecs, excludedWindowNumbers, 1.5, ^(NSDictionary<NSNumber *, id> *frozenByDisplayId) {
        ncap_show_selector_panels_on_main(
            token,
            purpose,
            showCrosshair,
            initialVideoFormat,
            initialAudioSource,
            cb,
            frozenByDisplayId
        );
    });
}

int32_t ncap_selector_start(
    int32_t purpose,
    int32_t freezeScreen,
    int32_t showCrosshair,
    int32_t initialVideoFormat,
    int32_t initialAudioSource,
    const char *dismissTitleUtf8,
    int32_t dismissDelayMs,
    ncap_selector_result_cb cb
) {
    if (!cb) return 0;
    NSString *dismissTitle = (dismissTitleUtf8 && dismissTitleUtf8[0] != '\0')
        ? [NSString stringWithUTF8String:dismissTitleUtf8]
        : nil;

    ncap_run_on_main_async(^{
        ncap_dismiss_ocr_progress_hud_on_main();
        BOOL hadActiveSession = (gActiveSelectorSession != nil);
        NSMutableSet<NSNumber *> *excludedForFreeze = [NSMutableSet set];
        if (gActiveSelectorSession) {
            [excludedForFreeze unionSet:gActiveSelectorSession.excludedWindowNumbers];
            [gActiveSelectorSession cancel];
        } else if (gPendingSelectorCb) {
            ncap_selector_result_cb prevCb = gPendingSelectorCb;
            gPendingSelectorCb = NULL;
            dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH, 0), ^{
                prevCb(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, NULL, 0, 0, 0, NULL, NULL);
            });
        }
        uint64_t token = ++gNextSelectorToken;
        gPendingSelectorCb = cb;
        ncap_install_selector_escape_hotkey_on_main();

        NSSet<NSNumber *> *overlayNums = ncap_collect_capture_overlay_window_numbers_on_main(dismissTitle);
        [excludedForFreeze unionSet:overlayNums];

        BOOL orderedOutAny = NO;
        for (NSWindow *win in [NSApp windows]) {
            if (!win.isVisible) continue;
            BOOL shouldHide = (dismissTitle.length > 0 && [win.title isEqualToString:dismissTitle]) ||
                [win.title isEqualToString:@"Aperçu presse-papiers"] ||
                [win.title isEqualToString:@"Noteelus Toast"];
            if (shouldHide) {
                if (win.windowNumber > 0) {
                    [excludedForFreeze addObject:@((uint32_t)win.windowNumber)];
                }
                [win orderOut:nil];
                orderedOutAny = YES;
            }
        }

        int32_t effectiveDelayMs = dismissDelayMs;
        if (!ncap_sck_screenshot_available() && (hadActiveSession || orderedOutAny)) {
            if (effectiveDelayMs < 45) effectiveDelayMs = 45;
        }
        NSSet<NSNumber *> *excludedCopy = [excludedForFreeze copy];
        if (effectiveDelayMs > 0) {
            dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)effectiveDelayMs * NSEC_PER_MSEC), dispatch_get_main_queue(), ^{
                if (gNextSelectorToken != token) return;
                ncap_present_selector_on_main(token, purpose, freezeScreen, showCrosshair, initialVideoFormat, initialAudioSource, excludedCopy, cb);
            });
        } else {
            ncap_present_selector_on_main(token, purpose, freezeScreen, showCrosshair, initialVideoFormat, initialAudioSource, excludedCopy, cb);
        }
    });
    return 1;
}

void ncap_selector_cancel(void) {
    ncap_run_on_main_async(^{
        ++gNextSelectorToken;
        ncap_dismiss_ocr_progress_hud_on_main();
        ncap_remove_selector_escape_hotkey_on_main();
        if (gPendingSelectorCb) {
            ncap_selector_result_cb pendingCb = gPendingSelectorCb;
            gPendingSelectorCb = NULL;
            dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_HIGH, 0), ^{
                pendingCb(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, NULL, 0, 0, 0, NULL, NULL);
            });
        }
        if (gActiveSelectorSession) {
            [gActiveSelectorSession cancel];
        } else {
            ncap_force_dismiss_selector_panels_on_main(nil, nil, NO);
        }
    });
}

// ---- VIDEO + AUDIO RECORDING ----

#define NCAP_MAX_CLICK_RIPPLES 16

typedef struct {
    CFAbsoluteTime timestamp;
    double normX;
    double normY;
    BOOL isRight;
} NcapClickRipple;

@class NcapRecorder;

@interface NcapCameraPreviewPanel : NSPanel
@property (nonatomic, weak) NcapRecorder *recorder;
@property (nonatomic, assign) NSPoint dragStartMouse;
@property (nonatomic, assign) NSPoint dragStartOrigin;
@end

@interface NcapRecorder : NSObject <AVCaptureAudioDataOutputSampleBufferDelegate, AVCaptureVideoDataOutputSampleBufferDelegate> {
@public
    NcapClickRipple _clickRipples[NCAP_MAX_CLICK_RIPPLES];
    int _clickRippleHead;
    int _clickRippleCount;
}
@property (nonatomic, strong) AVAssetWriter *writer;
@property (nonatomic, strong) AVAssetWriterInput *videoInput;
@property (nonatomic, strong) AVAssetWriterInputPixelBufferAdaptor *videoAdaptor;
@property (nonatomic, strong) AVAssetWriterInput *sysAudioInput;
@property (nonatomic, strong) AVAssetWriterInput *micAudioInput;
@property (nonatomic, strong) dispatch_queue_t writeQueue;
@property (nonatomic, strong) AVCaptureSession *micSession;
@property (nonatomic, strong) AVCaptureSession *legacyScreenSession;
@property (nonatomic, strong) AVCaptureSession *cameraSession;
@property (nonatomic, strong) AVCaptureVideoDataOutput *cameraVideoOutput;
@property (nonatomic, strong) NcapCameraPreviewPanel *cameraPreviewPanel;
@property (nonatomic, strong) id scStream; // SCStream on macOS 13+
@property (nonatomic, strong) id scOutputDelegate;
@property (nonatomic, strong) NSLock *overlayLock;
@property (nonatomic, assign) CVPixelBufferRef latestCameraBuffer;
@property (nonatomic, assign) CVPixelBufferRef prewarmFrame;
@property (nonatomic, assign) BOOL started;
@property (nonatomic, assign) BOOL paused;
@property (nonatomic, assign) BOOL micMuted;
@property (nonatomic, assign) BOOL cameraHidden;
@property (nonatomic, assign) BOOL stopping;
@property (nonatomic, assign) CMTime sessionStartTime;
@property (nonatomic, assign) CMTime pauseOffset;
@property (nonatomic, assign) CMTime pauseStartedAt;
@property (nonatomic, assign) BOOL hasPauseStart;
@property (nonatomic, assign) CMTime lastVideoPts;
@property (nonatomic, assign) BOOL hasLastVideoPts;
@property (nonatomic, assign) CMTime lastSysAudioPts;
@property (nonatomic, assign) BOOL hasLastSysAudioPts;
@property (nonatomic, assign) CMTime lastMicAudioPts;
@property (nonatomic, assign) BOOL hasLastMicAudioPts;
@property (nonatomic, assign) NSInteger videoFramesWritten;
@property (nonatomic, strong) NSError *streamError;
@property (nonatomic, assign) BOOL hasMic;
@property (nonatomic, assign) BOOL hasSysAudio;
@property (nonatomic, assign) BOOL hasCamera;
@property (nonatomic, assign) BOOL captureClicks;
@property (nonatomic, assign) BOOL captureKeystrokes;
@property (nonatomic, assign) CGRect captureRectCg;
@property (nonatomic, assign) int32_t videoWidth;
@property (nonatomic, assign) int32_t videoHeight;
@property (nonatomic, assign) double cameraNormX;
@property (nonatomic, assign) double cameraNormY;
@property (nonatomic, copy) NSString *keystrokeText;
@property (nonatomic, assign) CFAbsoluteTime keystrokeUpdatedAt;
@property (nonatomic, assign) BOOL keystrokeLastWasShortcut;
@property (nonatomic, strong) id clickGlobalMonitor;
@property (nonatomic, strong) id clickLocalMonitor;
@property (nonatomic, strong) id keyGlobalMonitor;
@property (nonatomic, strong) id keyLocalMonitor;
@property (nonatomic, assign) uint32_t targetWindowId;
@property (nonatomic, assign) CGDirectDisplayID targetDisplayId;
@property (nonatomic, copy) NSString *outputPath;
@end

@implementation NcapCameraPreviewPanel
- (BOOL)canBecomeKeyWindow { return NO; }
- (BOOL)canBecomeMainWindow { return NO; }
- (void)sendEvent:(NSEvent *)event {
    if (event.type == NSEventTypeLeftMouseDown) {
        self.dragStartMouse = [NSEvent mouseLocation];
        self.dragStartOrigin = self.frame.origin;
        return;
    } else if (event.type == NSEventTypeLeftMouseDragged) {
        NSPoint cur = [NSEvent mouseLocation];
        NSPoint newOrigin = NSMakePoint(
            self.dragStartOrigin.x + (cur.x - self.dragStartMouse.x),
            self.dragStartOrigin.y + (cur.y - self.dragStartMouse.y)
        );
        [self setFrameOrigin:newOrigin];
        NcapRecorder *rec = self.recorder;
        if (rec && rec.captureRectCg.size.width > 1.0 && rec.captureRectCg.size.height > 1.0) {
            NSScreen *primary = [NSScreen screens].firstObject;
            CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
            NSRect f = self.frame;
            CGFloat centerAppKitX = f.origin.x + f.size.width * 0.5;
            CGFloat centerAppKitY = f.origin.y + f.size.height * 0.5;
            CGFloat centerCgX = centerAppKitX;
            CGFloat centerCgY = primaryH - centerAppKitY;
            double nx = (centerCgX - rec.captureRectCg.origin.x) / rec.captureRectCg.size.width;
            double ny = (centerCgY - rec.captureRectCg.origin.y) / rec.captureRectCg.size.height;
            nx = fmax(0.06, fmin(0.94, nx));
            ny = fmax(0.08, fmin(0.92, ny));
            [rec.overlayLock lock];
            rec.cameraNormX = nx;
            rec.cameraNormY = ny;
            [rec.overlayLock unlock];
        }
        return;
    }
    [super sendEvent:event];
}
@end

static NSString *ncap_format_keystroke_event(NSEvent *ev, BOOL *outIsShortcut) {
    if (!ev) return nil;
    NSEventModifierFlags flags = ev.modifierFlags & (NSEventModifierFlagControl | NSEventModifierFlagOption | NSEventModifierFlagShift | NSEventModifierFlagCommand);
    BOOL hasShortcutMod = (flags & (NSEventModifierFlagControl | NSEventModifierFlagOption | NSEventModifierFlagCommand)) != 0;
    NSMutableString *mods = [NSMutableString string];
    if (flags & NSEventModifierFlagControl) [mods appendString:@"⌃"];
    if (flags & NSEventModifierFlagOption) [mods appendString:@"⌥"];
    if (flags & NSEventModifierFlagShift) [mods appendString:@"⇧"];
    if (flags & NSEventModifierFlagCommand) [mods appendString:@"⌘"];

    NSString *special = nil;
    switch (ev.keyCode) {
        case 36: case 76: special = @"↩"; break;
        case 51: special = @"⌫"; break;
        case 117: special = @"⌦"; break;
        case 48: special = @"⇥"; break;
        case 53: special = @"⎋"; break;
        case 49: special = @"␣"; break;
        case 123: special = @"←"; break;
        case 124: special = @"→"; break;
        case 125: special = @"↓"; break;
        case 126: special = @"↑"; break;
        case 122: special = @"F1"; break;
        case 120: special = @"F2"; break;
        case 99:  special = @"F3"; break;
        case 118: special = @"F4"; break;
        case 96:  special = @"F5"; break;
        case 97:  special = @"F6"; break;
        case 98:  special = @"F7"; break;
        case 100: special = @"F8"; break;
        case 101: special = @"F9"; break;
        case 109: special = @"F10"; break;
        case 103: special = @"F11"; break;
        case 111: special = @"F12"; break;
        default: break;
    }

    if (special) {
        if (outIsShortcut) *outIsShortcut = YES;
        if (hasShortcutMod || (flags & NSEventModifierFlagShift)) {
            return [mods stringByAppendingString:special];
        }
        return special;
    }

    if (hasShortcutMod) {
        if (outIsShortcut) *outIsShortcut = YES;
        NSString *key = ev.charactersIgnoringModifiers;
        if (key.length == 0) return nil;
        return [mods stringByAppendingString:[key uppercaseString]];
    }

    if (outIsShortcut) *outIsShortcut = NO;
    NSString *chars = ev.characters;
    if (chars.length == 0) return nil;
    unichar ch = [chars characterAtIndex:0];
    if (ch < 0x20 || ch == 0x7F || (ch >= 0xF700 && ch <= 0xF8FF)) return nil;
    return [chars substringWithRange:NSMakeRange(0, 1)];
}

static void ncap_record_click_event(NcapRecorder *rec, NSEvent *ev) {
    if (!rec || rec.stopping || rec.paused || !rec.captureClicks || !ev) return;
    if (rec.captureRectCg.size.width < 1.0 || rec.captureRectCg.size.height < 1.0) return;
    NSPoint appKitPt = [NSEvent mouseLocation];
    NSScreen *primary = [NSScreen screens].firstObject;
    CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
    CGFloat cgX = appKitPt.x;
    CGFloat cgY = primaryH - appKitPt.y;
    if (!CGRectContainsPoint(rec.captureRectCg, CGPointMake(cgX, cgY))) return;
    double nx = (cgX - rec.captureRectCg.origin.x) / rec.captureRectCg.size.width;
    double ny = (cgY - rec.captureRectCg.origin.y) / rec.captureRectCg.size.height;
    BOOL isRight = (ev.type == NSEventTypeRightMouseDown || ((ev.modifierFlags & NSEventModifierFlagControl) != 0));
    CFAbsoluteTime now = CFAbsoluteTimeGetCurrent();
    [rec.overlayLock lock];
    rec->_clickRipples[rec->_clickRippleHead].timestamp = now;
    rec->_clickRipples[rec->_clickRippleHead].normX = nx;
    rec->_clickRipples[rec->_clickRippleHead].normY = ny;
    rec->_clickRipples[rec->_clickRippleHead].isRight = isRight;
    rec->_clickRippleHead = (rec->_clickRippleHead + 1) % NCAP_MAX_CLICK_RIPPLES;
    if (rec->_clickRippleCount < NCAP_MAX_CLICK_RIPPLES) rec->_clickRippleCount += 1;
    [rec.overlayLock unlock];
}

static void ncap_record_key_event(NcapRecorder *rec, NSEvent *ev) {
    if (!rec || rec.stopping || rec.paused || !rec.captureKeystrokes || !ev) return;
    // Never capture keystrokes while macOS Secure Event Input is active (password fields).
    if (IsSecureEventInputEnabled()) return;
    BOOL isShortcut = NO;
    NSString *token = ncap_format_keystroke_event(ev, &isShortcut);
    if (token.length == 0) return;
    CFAbsoluteTime now = CFAbsoluteTimeGetCurrent();
    [rec.overlayLock lock];
    BOOL reset = isShortcut ||
        rec.keystrokeLastWasShortcut ||
        rec.keystrokeText.length == 0 ||
        (now - rec.keystrokeUpdatedAt) > 1.1;
    if (reset) {
        rec.keystrokeText = token;
    } else {
        NSString *joined = [rec.keystrokeText stringByAppendingString:token];
        if (joined.length > 18) {
            joined = [joined substringFromIndex:(joined.length - 18)];
        }
        rec.keystrokeText = joined;
    }
    rec.keystrokeLastWasShortcut = isShortcut;
    rec.keystrokeUpdatedAt = now;
    [rec.overlayLock unlock];
}

static CGImageRef ncap_create_cgimage_from_bgra_buffer(CVPixelBufferRef pixelBuffer) {
    if (!pixelBuffer) return NULL;
    if (CVPixelBufferLockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly) != kCVReturnSuccess) return NULL;
    size_t w = CVPixelBufferGetWidth(pixelBuffer);
    size_t h = CVPixelBufferGetHeight(pixelBuffer);
    size_t bpr = CVPixelBufferGetBytesPerRow(pixelBuffer);
    void *base = CVPixelBufferGetBaseAddress(pixelBuffer);
    if (!base || w == 0 || h == 0) {
        CVPixelBufferUnlockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly);
        return NULL;
    }
    NSData *copy = [NSData dataWithBytes:base length:(bpr * h)];
    CVPixelBufferUnlockBaseAddress(pixelBuffer, kCVPixelBufferLock_ReadOnly);
    CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
    CGDataProviderRef provider = CGDataProviderCreateWithCFData((__bridge CFDataRef)copy);
    CGImageRef img = CGImageCreate(
        w, h, 8, 32, bpr, cs,
        (CGBitmapInfo)(kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst),
        provider, NULL, false, kCGRenderingIntentDefault
    );
    CGDataProviderRelease(provider);
    CGColorSpaceRelease(cs);
    return img;
}

static void ncap_draw_rounded_rect(CGContextRef ctx, CGRect rect, CGFloat radius) {
    CGPathRef path = CGPathCreateWithRoundedRect(rect, radius, radius, NULL);
    CGContextAddPath(ctx, path);
    CGPathRelease(path);
}

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
API_AVAILABLE(macos(13.0))
@interface NcapSCOutput : NSObject <SCStreamOutput, SCStreamDelegate>
@property (nonatomic, weak) NcapRecorder *recorder;
@end
#endif

@implementation NcapRecorder

- (instancetype)init {
    self = [super init];
    if (self) {
        _overlayLock = [NSLock new];
        _cameraNormX = 0.12;
        _cameraNormY = 0.84;
    }
    return self;
}

- (void)dealloc {
    if (_latestCameraBuffer) {
        CVBufferRelease(_latestCameraBuffer);
        _latestCameraBuffer = NULL;
    }
    if (_prewarmFrame) {
        CVBufferRelease(_prewarmFrame);
        _prewarmFrame = NULL;
    }
}

- (CVPixelBufferRef)createCompositedBufferFrom:(CVPixelBufferRef)srcBuf
                                       ripples:(const NcapClickRipple *)ripples
                                   rippleCount:(int)rippleCount
                                           now:(CFAbsoluteTime)now
                                  keystrokeStr:(NSString *)keystrokeStr
                                keystrokeAlpha:(CGFloat)keystrokeAlpha
                                  cameraBuffer:(CVPixelBufferRef)cameraBuffer
                                   cameraNormX:(double)camNX
                                   cameraNormY:(double)camNY {
    size_t dstW = self.videoWidth > 0 ? (size_t)self.videoWidth : CVPixelBufferGetWidth(srcBuf);
    size_t dstH = self.videoHeight > 0 ? (size_t)self.videoHeight : CVPixelBufferGetHeight(srcBuf);
    if (dstW == 0 || dstH == 0) return NULL;

    CVPixelBufferRef dstBuf = NULL;
    CVReturn cr = kCVReturnError;
    if (self.videoAdaptor && self.videoAdaptor.pixelBufferPool) {
        cr = CVPixelBufferPoolCreatePixelBuffer(kCFAllocatorDefault, self.videoAdaptor.pixelBufferPool, &dstBuf);
    }
    if (cr != kCVReturnSuccess || !dstBuf) {
        NSDictionary *attrs = @{
            (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA),
            (id)kCVPixelBufferWidthKey: @(dstW),
            (id)kCVPixelBufferHeightKey: @(dstH),
            (id)kCVPixelBufferCGImageCompatibilityKey: @YES,
            (id)kCVPixelBufferCGBitmapContextCompatibilityKey: @YES,
        };
        cr = CVPixelBufferCreate(kCFAllocatorDefault, dstW, dstH, kCVPixelFormatType_32BGRA, (__bridge CFDictionaryRef)attrs, &dstBuf);
        if (cr != kCVReturnSuccess || !dstBuf) return NULL;
    }

    size_t srcW = CVPixelBufferGetWidth(srcBuf);
    size_t srcH = CVPixelBufferGetHeight(srcBuf);
    BOOL copiedRaw = NO;
    if (srcW == dstW && srcH == dstH) {
        if (CVPixelBufferLockBaseAddress(srcBuf, kCVPixelBufferLock_ReadOnly) == kCVReturnSuccess) {
            if (CVPixelBufferLockBaseAddress(dstBuf, 0) == kCVReturnSuccess) {
                uint8_t *srcBase = (uint8_t *)CVPixelBufferGetBaseAddress(srcBuf);
                uint8_t *dstBase = (uint8_t *)CVPixelBufferGetBaseAddress(dstBuf);
                size_t srcBpr = CVPixelBufferGetBytesPerRow(srcBuf);
                size_t dstBpr = CVPixelBufferGetBytesPerRow(dstBuf);
                size_t copyBytes = srcBpr < dstBpr ? srcBpr : dstBpr;
                if (srcBase && dstBase && copyBytes > 0) {
                    for (size_t row = 0; row < dstH; row++) {
                        memcpy(dstBase + row * dstBpr, srcBase + row * srcBpr, copyBytes);
                    }
                    copiedRaw = YES;
                }
                CVPixelBufferUnlockBaseAddress(dstBuf, 0);
            }
            CVPixelBufferUnlockBaseAddress(srcBuf, kCVPixelBufferLock_ReadOnly);
        }
    }

    if (CVPixelBufferLockBaseAddress(dstBuf, 0) != kCVReturnSuccess) {
        CVBufferRelease(dstBuf);
        return NULL;
    }
    void *dstBase = CVPixelBufferGetBaseAddress(dstBuf);
    size_t dstBpr = CVPixelBufferGetBytesPerRow(dstBuf);
    CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
    CGContextRef ctx = CGBitmapContextCreate(
        dstBase, dstW, dstH, 8, dstBpr, cs,
        (CGBitmapInfo)(kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst)
    );
    CGColorSpaceRelease(cs);

    if (!ctx) {
        CVPixelBufferUnlockBaseAddress(dstBuf, 0);
        CVBufferRelease(dstBuf);
        return NULL;
    }

    if (!copiedRaw) {
        CGImageRef srcImg = ncap_create_cgimage_from_bgra_buffer(srcBuf);
        if (srcImg) {
            CGContextDrawImage(ctx, CGRectMake(0, 0, dstW, dstH), srcImg);
            CGImageRelease(srcImg);
        }
    }

    double minDim = (double)(dstW < dstH ? dstW : dstH);

    // 1. Click ripples (expanding eased-out ring + soft center flash)
    for (int i = 0; i < rippleCount; i++) {
        double age = now - ripples[i].timestamp;
        if (age < 0.0 || age > 0.45) continue;
        double t = age / 0.45;
        double eased = 1.0 - pow(1.0 - t, 3.0);
        double alpha = 1.0 - t;
        CGFloat cx = (CGFloat)(ripples[i].normX * (double)dstW);
        CGFloat cy = (CGFloat)((1.0 - ripples[i].normY) * (double)dstH);
        CGFloat baseScale = fmax(0.75, fmin(2.0, minDim / 720.0));
        CGFloat maxR = 34.0 * baseScale;
        CGFloat r = (CGFloat)(6.0 * baseScale + (maxR - 6.0 * baseScale) * eased);
        CGRect ringRect = CGRectMake(cx - r, cy - r, r * 2.0, r * 2.0);
        CGContextSaveGState(ctx);
        if (ripples[i].isRight) {
            CGContextSetRGBStrokeColor(ctx, 1.0, 0.72, 0.22, alpha * 0.9);
            CGContextSetRGBFillColor(ctx, 1.0, 0.72, 0.22, alpha * 0.22);
        } else {
            CGContextSetRGBStrokeColor(ctx, 0.29, 0.64, 1.0, alpha * 0.92);
            CGContextSetRGBFillColor(ctx, 0.29, 0.64, 1.0, alpha * 0.20);
        }
        CGContextFillEllipseInRect(ctx, ringRect);
        CGContextSetLineWidth(ctx, 3.0 * baseScale);
        CGContextStrokeEllipseInRect(ctx, ringRect);
        CGContextRestoreGState(ctx);
    }

    // 2. Camera PiP circle (center-cropped & mirrored horizontally)
    if (cameraBuffer) {
        CGImageRef camImg = ncap_create_cgimage_from_bgra_buffer(cameraBuffer);
        if (camImg) {
            CGFloat diam = (CGFloat)fmax(96.0, fmin(280.0, minDim * 0.22));
            CGFloat cx = (CGFloat)(camNX * (double)dstW);
            CGFloat cy = (CGFloat)((1.0 - camNY) * (double)dstH);
            CGFloat half = diam * 0.5;
            if (cx < half + 8.0) cx = half + 8.0;
            if (cx > (CGFloat)dstW - half - 8.0) cx = (CGFloat)dstW - half - 8.0;
            if (cy < half + 8.0) cy = half + 8.0;
            if (cy > (CGFloat)dstH - half - 8.0) cy = (CGFloat)dstH - half - 8.0;
            CGRect pipRect = CGRectMake(cx - half, cy - half, diam, diam);

            size_t cw = CGImageGetWidth(camImg);
            size_t ch = CGImageGetHeight(camImg);
            CGImageRef croppedCam = NULL;
            if (cw > 0 && ch > 0) {
                size_t side = cw < ch ? cw : ch;
                CGRect sq = CGRectMake((CGFloat)(cw - side) * 0.5, (CGFloat)(ch - side) * 0.5, (CGFloat)side, (CGFloat)side);
                croppedCam = CGImageCreateWithImageInRect(camImg, sq);
            }
            CGImageRef drawCam = croppedCam ? croppedCam : camImg;

            CGContextSaveGState(ctx);
            CGContextSetShadowWithColor(ctx, CGSizeMake(0, -3), 10.0, [NSColor colorWithWhite:0.0 alpha:0.38].CGColor);
            CGContextSetRGBFillColor(ctx, 0.08, 0.08, 0.1, 1.0);
            CGContextFillEllipseInRect(ctx, pipRect);
            CGContextRestoreGState(ctx);

            CGContextSaveGState(ctx);
            CGContextAddEllipseInRect(ctx, pipRect);
            CGContextClip(ctx);
            CGContextTranslateCTM(ctx, pipRect.origin.x + pipRect.size.width, pipRect.origin.y);
            CGContextScaleCTM(ctx, -1.0, 1.0);
            CGContextDrawImage(ctx, CGRectMake(0, 0, pipRect.size.width, pipRect.size.height), drawCam);
            CGContextRestoreGState(ctx);

            CGContextSaveGState(ctx);
            CGContextSetRGBStrokeColor(ctx, 1.0, 1.0, 1.0, 0.92);
            CGContextSetLineWidth(ctx, fmax(2.0, diam * 0.02));
            CGContextStrokeEllipseInRect(ctx, CGRectInset(pipRect, 1.0, 1.0));
            CGContextRestoreGState(ctx);

            if (croppedCam) CGImageRelease(croppedCam);
            CGImageRelease(camImg);
        }
    }

    // 3. Keystroke HUD pill (bottom-center, drawn thread-safely via CoreText)
    if (keystrokeStr.length > 0 && keystrokeAlpha > 0.01) {
        CGFloat scale = (CGFloat)fmax(0.85, fmin(2.2, minDim / 720.0));
        CGFloat fontSize = 20.0 * scale;
        CTFontRef font = CTFontCreateUIFontForLanguage(kCTFontUIFontSystem, fontSize, NULL);
        if (!font) {
            font = CTFontCreateWithName(CFSTR("HelveticaNeue-Medium"), fontSize, NULL);
        }
        CGColorSpaceRef txtCs = CGColorSpaceCreateDeviceRGB();
        CGFloat whiteComps[4] = {1.0, 1.0, 1.0, keystrokeAlpha};
        CGColorRef txtColor = CGColorCreate(txtCs, whiteComps);
        NSDictionary *attrs = @{
            (id)kCTFontAttributeName: (__bridge id)font,
            (id)kCTForegroundColorAttributeName: (__bridge id)txtColor,
        };
        NSAttributedString *attrStr = [[NSAttributedString alloc] initWithString:keystrokeStr attributes:attrs];
        CTLineRef line = CTLineCreateWithAttributedString((__bridge CFAttributedStringRef)attrStr);
        CGFloat ascent = 0, descent = 0, leading = 0;
        double textW = CTLineGetTypographicBounds(line, &ascent, &descent, &leading);
        CGFloat padX = 16.0 * scale;
        CGFloat padY = 9.0 * scale;
        CGFloat pillW = (CGFloat)textW + padX * 2.0;
        CGFloat pillH = ascent + descent + padY * 2.0;
        CGFloat pillX = ((CGFloat)dstW - pillW) * 0.5;
        CGFloat pillY = fmax(24.0, (CGFloat)dstH * 0.06);
        CGRect pillRect = CGRectMake(pillX, pillY, pillW, pillH);

        CGContextSaveGState(ctx);
        ncap_draw_rounded_rect(ctx, pillRect, 11.0 * scale);
        CGContextSetRGBFillColor(ctx, 0.08, 0.09, 0.11, 0.80 * keystrokeAlpha);
        CGContextFillPath(ctx);

        ncap_draw_rounded_rect(ctx, CGRectInset(pillRect, 0.5, 0.5), 11.0 * scale);
        CGContextSetRGBStrokeColor(ctx, 1.0, 1.0, 1.0, 0.22 * keystrokeAlpha);
        CGContextSetLineWidth(ctx, 1.2 * scale);
        CGContextStrokePath(ctx);

        CGContextSetTextMatrix(ctx, CGAffineTransformIdentity);
        CGContextSetTextPosition(ctx, pillX + padX, pillY + padY + descent);
        CTLineDraw(line, ctx);
        CGContextRestoreGState(ctx);

        CFRelease(line);
        CGColorRelease(txtColor);
        CGColorSpaceRelease(txtCs);
        if (font) CFRelease(font);
    }

    CGContextRelease(ctx);
    CVPixelBufferUnlockBaseAddress(dstBuf, 0);
    return dstBuf;
}

- (void)writePixelBufferOnWriteQueue:(CVPixelBufferRef)imgBuf pts:(CMTime)pts {
    CVPixelBufferRef composited = NULL;
    CVPixelBufferRef camSnapshot = NULL;
    @try {
        if (!self.started) {
            if (self.writer.status != AVAssetWriterStatusUnknown) return;
            if ([self.writer startWriting]) {
                [self.writer startSessionAtSourceTime:pts];
                self.sessionStartTime = pts;
                self.started = YES;
            } else {
                return;
            }
        }

        if (!self.started || self.writer.status != AVAssetWriterStatusWriting) return;
        if (!self.videoInput.isReadyForMoreMediaData) return;
        if (self.hasLastVideoPts && CMTimeCompare(pts, self.lastVideoPts) <= 0) return;

        // Gather active overlay state
        CFAbsoluteTime now = CFAbsoluteTimeGetCurrent();
        NcapClickRipple activeRipples[NCAP_MAX_CLICK_RIPPLES];
        int activeRippleCount = 0;
        NSString *ksText = nil;
        CGFloat ksAlpha = 0.0;
        double camNX = 0.12;
        double camNY = 0.84;

        if (self.captureClicks || self.captureKeystrokes || (self.hasCamera && !self.cameraHidden)) {
            [self.overlayLock lock];
            if (self.captureClicks) {
                for (int i = 0; i < self->_clickRippleCount; i++) {
                    double age = now - self->_clickRipples[i].timestamp;
                    if (age >= 0.0 && age <= 0.45 && activeRippleCount < NCAP_MAX_CLICK_RIPPLES) {
                        activeRipples[activeRippleCount++] = self->_clickRipples[i];
                    }
                }
            }
            if (self.captureKeystrokes && self.keystrokeText.length > 0) {
                double age = now - self.keystrokeUpdatedAt;
                if (age >= 0.0 && age <= 1.9) {
                    ksText = [self.keystrokeText copy];
                    ksAlpha = (age <= 1.6) ? 1.0 : (CGFloat)((1.9 - age) / 0.3);
                }
            }
            if (self.hasCamera && !self.cameraHidden && self.latestCameraBuffer) {
                camSnapshot = self.latestCameraBuffer;
                CVBufferRetain(camSnapshot);
                camNX = self.cameraNormX;
                camNY = self.cameraNormY;
            }
            [self.overlayLock unlock];
        }

        BOOL needsComposite = (activeRippleCount > 0) || (ksText.length > 0 && ksAlpha > 0.01) || (camSnapshot != NULL);
        CVPixelBufferRef bufToAppend = imgBuf;
        if (needsComposite) {
            composited = [self createCompositedBufferFrom:imgBuf
                                                  ripples:activeRipples
                                              rippleCount:activeRippleCount
                                                      now:now
                                             keystrokeStr:ksText
                                           keystrokeAlpha:ksAlpha
                                             cameraBuffer:camSnapshot
                                              cameraNormX:camNX
                                              cameraNormY:camNY];
            if (composited) {
                bufToAppend = composited;
            }
        }

        BOOL ok = NO;
        if (self.videoAdaptor) {
            ok = [self.videoAdaptor appendPixelBuffer:bufToAppend withPresentationTime:pts];
        }
        if (ok) {
            self.lastVideoPts = pts;
            self.hasLastVideoPts = YES;
            self.videoFramesWritten += 1;
        }
    } @catch (NSException *ex) {
        if (!self.streamError) {
            self.streamError = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                                  code:-1
                                              userInfo:@{NSLocalizedDescriptionKey: ex.reason ?: @"Video sample append exception"}];
        }
    } @finally {
        if (composited) CVBufferRelease(composited);
        if (camSnapshot) CVBufferRelease(camSnapshot);
    }
}

- (void)appendVideoSample:(CMSampleBufferRef)sampleBuffer {
    if (!sampleBuffer || !CMSampleBufferDataIsReady(sampleBuffer)) return;
    CVImageBufferRef imgBuf = CMSampleBufferGetImageBuffer(sampleBuffer);
    if (!imgBuf) return;
    CMTime rawPts = CMSampleBufferGetPresentationTimeStamp(sampleBuffer);
    if (!CMTIME_IS_VALID(rawPts) || CMTIME_IS_INDEFINITE(rawPts)) return;

    CVBufferRetain(imgBuf);
    dispatch_async(self.writeQueue, ^{
        @try {
            if (self.stopping) return;
            if (self.paused) {
                if (!self.started) {
                    if (self.prewarmFrame) {
                        CVBufferRelease(self.prewarmFrame);
                    }
                    CVBufferRetain(imgBuf);
                    self.prewarmFrame = (CVPixelBufferRef)imgBuf;
                }
                return;
            }
            CMTime pts = CMTimeSubtract(rawPts, self.pauseOffset);
            if (!CMTIME_IS_VALID(pts) || CMTIME_IS_INDEFINITE(pts)) return;
            [self writePixelBufferOnWriteQueue:(CVPixelBufferRef)imgBuf pts:pts];
        } @finally {
            CVBufferRelease(imgBuf);
        }
    });
}

- (void)appendAudioSample:(CMSampleBufferRef)sampleBuffer isMic:(BOOL)isMic {
    if (!sampleBuffer || !CMSampleBufferDataIsReady(sampleBuffer)) return;
    if (CMSampleBufferGetNumSamples(sampleBuffer) <= 0) return;
    if (isMic && self.micMuted) return;
    CMTime rawPts = CMSampleBufferGetPresentationTimeStamp(sampleBuffer);
    if (!CMTIME_IS_VALID(rawPts) || CMTIME_IS_INDEFINITE(rawPts)) return;

    CMTime hostPts = rawPts;
    if (isMic) {
        AVCaptureSession *session = self.micSession;
        CMClockRef srcClock = NULL;
        if (session) {
            if (@available(macOS 12.3, *)) {
                srcClock = session.synchronizationClock;
            }
            if (!srcClock) {
                srcClock = session.masterClock;
            }
        }
        CMClockRef hostClock = CMClockGetHostTimeClock();
        if (srcClock && srcClock != hostClock) {
            hostPts = CMSyncConvertTime(rawPts, srcClock, hostClock);
        }
        if (!CMTIME_IS_VALID(hostPts) || CMTIME_IS_INDEFINITE(hostPts)) {
            hostPts = CMClockGetTime(hostClock);
        }
    }

    CFRetain(sampleBuffer);
    dispatch_async(self.writeQueue, ^{
        CMSampleBufferRef retimed = NULL;
        @try {
            if (self.stopping || self.paused || !self.started) return;
            if (self.writer.status != AVAssetWriterStatusWriting) return;

            CMTime pts = CMTimeSubtract(hostPts, self.pauseOffset);
            if (!CMTIME_IS_VALID(pts) || CMTIME_IS_INDEFINITE(pts)) return;
            if (CMTimeCompare(pts, self.sessionStartTime) < 0) return;

            AVAssetWriterInput *target = isMic ? self.micAudioInput : self.sysAudioInput;
            if (!target || !target.isReadyForMoreMediaData) return;

            if (isMic) {
                if (self.hasLastMicAudioPts && CMTimeCompare(pts, self.lastMicAudioPts) <= 0) return;
            } else {
                if (self.hasLastSysAudioPts && CMTimeCompare(pts, self.lastSysAudioPts) <= 0) return;
            }

            CMSampleBufferRef toAppend = sampleBuffer;
            if (CMTimeCompare(pts, rawPts) != 0) {
                CMSampleTimingInfo timing;
                timing.duration = CMSampleBufferGetDuration(sampleBuffer);
                timing.presentationTimeStamp = pts;
                timing.decodeTimeStamp = kCMTimeInvalid;
                OSStatus copyStatus = CMSampleBufferCreateCopyWithNewTiming(
                    kCFAllocatorDefault,
                    sampleBuffer,
                    1,
                    &timing,
                    &retimed
                );
                if (copyStatus != noErr || !retimed) return;
                toAppend = retimed;
            }

            if ([target appendSampleBuffer:toAppend]) {
                if (isMic) {
                    self.lastMicAudioPts = pts;
                    self.hasLastMicAudioPts = YES;
                } else {
                    self.lastSysAudioPts = pts;
                    self.hasLastSysAudioPts = YES;
                }
            }
        } @catch (NSException *ex) {
            if (!self.streamError) {
                self.streamError = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                                      code:-2
                                                  userInfo:@{NSLocalizedDescriptionKey: ex.reason ?: @"Audio sample append exception"}];
            }
        } @finally {
            if (retimed) CFRelease(retimed);
            CFRelease(sampleBuffer);
        }
    });
}

- (void)captureOutput:(AVCaptureOutput *)output
didOutputSampleBuffer:(CMSampleBufferRef)sampleBuffer
       fromConnection:(AVCaptureConnection *)connection {
    if (output == self.cameraVideoOutput) {
        CVImageBufferRef camBuf = CMSampleBufferGetImageBuffer(sampleBuffer);
        if (!camBuf) return;
        CVBufferRetain(camBuf);
        [self.overlayLock lock];
        CVPixelBufferRef prev = self.latestCameraBuffer;
        self.latestCameraBuffer = (CVPixelBufferRef)camBuf;
        [self.overlayLock unlock];
        if (prev) CVBufferRelease(prev);
    } else if ([output isKindOfClass:[AVCaptureVideoDataOutput class]]) {
        [self appendVideoSample:sampleBuffer];
    } else if ([output isKindOfClass:[AVCaptureAudioDataOutput class]]) {
        [self appendAudioSample:sampleBuffer isMic:YES];
    }
}

@end

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
@implementation NcapSCOutput
- (void)stream:(SCStream *)stream didOutputSampleBuffer:(CMSampleBufferRef)sampleBuffer ofType:(SCStreamOutputType)type {
    NcapRecorder *rec = self.recorder;
    if (!rec || !sampleBuffer || !CMSampleBufferDataIsReady(sampleBuffer)) return;
    if (type == SCStreamOutputTypeScreen) {
        CFArrayRef attachments = CMSampleBufferGetSampleAttachmentsArray(sampleBuffer, false);
        if (attachments && CFArrayGetCount(attachments) > 0) {
            NSDictionary *info = (__bridge NSDictionary *)CFArrayGetValueAtIndex(attachments, 0);
            NSNumber *statusVal = info[SCStreamFrameInfoStatus];
            if (statusVal && statusVal.integerValue != SCFrameStatusComplete) {
                return;
            }
        }
        if (!CMSampleBufferGetImageBuffer(sampleBuffer)) return;
        [rec appendVideoSample:sampleBuffer];
    } else if (type == SCStreamOutputTypeAudio) {
        [rec appendAudioSample:sampleBuffer isMic:NO];
    }
}

- (void)stream:(SCStream *)stream didStopWithError:(NSError *)error {
    NcapRecorder *rec = self.recorder;
    if (!rec || !error) return;
    dispatch_async(rec.writeQueue, ^{
        if (!rec.streamError) rec.streamError = error;
    });
}
@end
#endif

static NSMutableDictionary<NSNumber *, NcapRecorder *> *gRecorders = nil;
static int64_t gNextRecHandle = 1;

static NSObject *ncap_recorders_lock(void) {
    static NSObject *lock = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        lock = [NSObject new];
    });
    return lock;
}

static void ncap_refresh_active_recorders_for_overlay_on_main(void) {
    NSMutableArray<NcapRecorder *> *toUpdate = [NSMutableArray array];
    @synchronized(ncap_recorders_lock()) {
        for (NcapRecorder *rec in gRecorders.allValues) {
            if (!rec.stopping && rec.scStream != nil && rec.targetWindowId == 0) {
                [toUpdate addObject:rec];
            }
        }
    }
    if (toUpdate.count == 0) return;

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
        NSSet<NSNumber *> *excludedNums = ncap_collect_capture_overlay_window_numbers_on_main(nil);
        pid_t selfPid = [NSProcessInfo processInfo].processIdentifier;
        [SCShareableContent getShareableContentExcludingDesktopWindows:NO
                                                   onScreenWindowsOnly:YES
                                                     completionHandler:^(SCShareableContent *sc, NSError *err) {
            if (err || !sc || sc.displays.count == 0) return;
            for (NcapRecorder *rec in toUpdate) {
                if (rec.stopping || !rec.scStream) continue;
                SCDisplay *pickedDisplay = nil;
                for (SCDisplay *disp in sc.displays) {
                    if (disp.displayID == rec.targetDisplayId) {
                        pickedDisplay = disp;
                        break;
                    }
                }
                if (!pickedDisplay) pickedDisplay = sc.displays.firstObject;
                if (!pickedDisplay) continue;
                NSMutableArray<SCWindow *> *excludedWins = [NSMutableArray array];
                for (SCWindow *win in sc.windows) {
                    if ([excludedNums containsObject:@(win.windowID)]) {
                        [excludedWins addObject:win];
                        continue;
                    }
                    if (win.owningApplication.processID == selfPid &&
                        ncap_is_capture_window_title(win.title)) {
                        [excludedWins addObject:win];
                    }
                }
                SCContentFilter *newFilter = [[SCContentFilter alloc] initWithDisplay:pickedDisplay excludingWindows:excludedWins];
                if (newFilter) {
                    [(SCStream *)rec.scStream updateContentFilter:newFilter completionHandler:^(NSError *updateErr) {
                        (void)updateErr;
                    }];
                }
            }
        }];
    }
#endif
}

static int32_t ncap_even_int(double v, int32_t minVal) {
    int32_t i = (int32_t)llround(v);
    if (i < minVal) i = minVal;
    if ((i % 2) != 0) i += 1;
    return i;
}

static BOOL ncap_rec_configure_writer(
    NcapRecorder *rec,
    NSURL *outUrl,
    NSDictionary *videoSettings,
    NSDictionary *srcAttr,
    NSDictionary *audioSettings,
    BOOL includeSysAudio,
    BOOL includeMicAudio,
    NSError **outErr
) {
    NSError *writerErr = nil;
    AVAssetWriter *writer = [AVAssetWriter assetWriterWithURL:outUrl fileType:AVFileTypeMPEG4 error:&writerErr];
    if (!writer || writerErr) {
        if (outErr) *outErr = writerErr;
        return NO;
    }
    AVAssetWriterInput *vIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeVideo outputSettings:videoSettings];
    vIn.expectsMediaDataInRealTime = YES;
    AVAssetWriterInputPixelBufferAdaptor *vAdaptor = [AVAssetWriterInputPixelBufferAdaptor
        assetWriterInputPixelBufferAdaptorWithAssetWriterInput:vIn
                                   sourcePixelBufferAttributes:srcAttr];
    if ([writer canAddInput:vIn]) [writer addInput:vIn];

    rec.writer = writer;
    rec.videoInput = vIn;
    rec.videoAdaptor = vAdaptor;
    rec.sysAudioInput = nil;
    rec.hasSysAudio = NO;
    rec.micAudioInput = nil;
    rec.hasMic = NO;

    if (includeSysAudio) {
        AVAssetWriterInput *sysIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeAudio outputSettings:audioSettings];
        sysIn.expectsMediaDataInRealTime = YES;
        if ([writer canAddInput:sysIn]) {
            [writer addInput:sysIn];
            rec.sysAudioInput = sysIn;
            rec.hasSysAudio = YES;
        }
    }
    if (includeMicAudio) {
        AVAssetWriterInput *micIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeAudio outputSettings:audioSettings];
        micIn.expectsMediaDataInRealTime = YES;
        if ([writer canAddInput:micIn]) {
            [writer addInput:micIn];
            rec.micAudioInput = micIn;
            rec.hasMic = YES;
        }
    }
    return YES;
}

int64_t ncap_rec_start(
    const char *outMp4Path,
    double x,
    double y,
    double w,
    double h,
    uint32_t windowId,
    int32_t fps,
    int32_t captureMic,
    int32_t captureSystemAudio,
    int32_t videoQuality,
    int32_t captureClicks,
    int32_t captureKeystrokes,
    int32_t recordCamera,
    int32_t startPaused,
    char *errBuf,
    int32_t errLen
) {
    if (!outMp4Path) return 0;
    NSString *outPath = [NSString stringWithUTF8String:outMp4Path];
    [[NSFileManager defaultManager] removeItemAtPath:outPath error:nil];
    NSURL *outUrl = [NSURL fileURLWithPath:outPath];

    __block double backingScale = 1.0;
    ncap_run_on_main_sync(^{
        NSScreen *primary = [NSScreen screens].firstObject;
        CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
        NSRect targetAppKit = NSMakeRect(x, primaryH - (y + h), fmax(1.0, w), fmax(1.0, h));
        for (NSScreen *scr in [NSScreen screens]) {
            if (NSIntersectsRect(scr.frame, targetAppKit)) {
                if (scr.backingScaleFactor > backingScale) backingScale = scr.backingScaleFactor;
            }
        }
    });

    double scale = 1.0;
    double maxLongSide = 1920.0;
    int64_t bpp = 5LL;
    int64_t minBitrate = 1200000LL;
    int64_t maxBitrate = 12000000LL;
    if (videoQuality == 0) { // LOW
        scale = 1.0;
        maxLongSide = 1280.0;
        bpp = 2LL;
        minBitrate = 500000LL;
        maxBitrate = 3500000LL;
    } else if (videoQuality == 2) { // HIGH
        scale = fmin(backingScale, 2.0);
        maxLongSide = 3840.0;
        bpp = 7LL;
        minBitrate = 2500000LL;
        maxBitrate = 30000000LL;
    }
    double scaledW = fmax(64.0, w * scale);
    double scaledH = fmax(64.0, h * scale);
    double longSide = fmax(scaledW, scaledH);
    if (longSide > maxLongSide) {
        double ratio = maxLongSide / longSide;
        scaledW *= ratio;
        scaledH *= ratio;
    }
    int32_t targetW = ncap_even_int(scaledW, 64);
    int32_t targetH = ncap_even_int(scaledH, 64);
    int32_t clampedFps = fps > 0 ? fps : 30;
    int64_t bitrate = (int64_t)targetW * (int64_t)targetH * bpp;
    if (bitrate < minBitrate) bitrate = minBitrate;
    if (bitrate > maxBitrate) bitrate = maxBitrate;

    NSDictionary *videoSettings = @{
        AVVideoCodecKey: AVVideoCodecTypeH264,
        AVVideoWidthKey: @(targetW),
        AVVideoHeightKey: @(targetH),
        AVVideoCompressionPropertiesKey: @{
            AVVideoAverageBitRateKey: @(bitrate),
            AVVideoMaxKeyFrameIntervalKey: @(clampedFps * 2),
            AVVideoProfileLevelKey: AVVideoProfileLevelH264HighAutoLevel,
        },
    };
    NSDictionary *srcAttr = @{
        (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA),
        (id)kCVPixelBufferWidthKey: @(targetW),
        (id)kCVPixelBufferHeightKey: @(targetH),
    };

    AudioChannelLayout stereoLayout = {0};
    stereoLayout.mChannelLayoutTag = kAudioChannelLayoutTag_Stereo;
    NSData *stereoLayoutData = [NSData dataWithBytes:&stereoLayout length:sizeof(stereoLayout)];

    NSDictionary *audioSettings = @{
        AVFormatIDKey: @(kAudioFormatMPEG4AAC),
        AVSampleRateKey: @(48000),
        AVNumberOfChannelsKey: @(2),
        AVEncoderBitRateKey: @(128000),
        AVChannelLayoutKey: stereoLayoutData,
    };

    NcapRecorder *rec = [NcapRecorder new];
    rec.outputPath = outPath;
    rec.targetWindowId = windowId;
    rec.captureRectCg = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
    rec.videoWidth = targetW;
    rec.videoHeight = targetH;
    rec.captureClicks = (captureClicks != 0);
    rec.captureKeystrokes = (captureKeystrokes != 0);
    rec.writeQueue = dispatch_queue_create("com.melanoxy.noteelus.capture.write", DISPATCH_QUEUE_SERIAL);
    rec.pauseOffset = kCMTimeZero;
    rec.paused = (startPaused != 0);
    rec.hasPauseStart = NO;

    BOOL canSystemAudio = NO;
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
        canSystemAudio = (captureSystemAudio != 0);
    }
#endif

    AVCaptureDeviceInput *micDevIn = nil;
    if (captureMic) {
        AVAuthorizationStatus micAuth = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeAudio];
        if (micAuth == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:AVMediaTypeAudio completionHandler:^(BOOL granted) {}];
        }
        if (micAuth == AVAuthorizationStatusAuthorized) {
            AVCaptureDevice *micDev = [AVCaptureDevice defaultDeviceWithMediaType:AVMediaTypeAudio];
            if (micDev) {
                NSError *micErr = nil;
                AVCaptureDeviceInput *devIn = [AVCaptureDeviceInput deviceInputWithDevice:micDev error:&micErr];
                if (devIn && !micErr) {
                    micDevIn = devIn;
                }
            }
        }
    }

    NSError *writerErr = nil;
    if (!ncap_rec_configure_writer(rec, outUrl, videoSettings, srcAttr, audioSettings, canSystemAudio, (micDevIn != nil), &writerErr)) {
        ncap_write_err(writerErr, "Failed to create AVAssetWriter", errBuf, errLen);
        return 0;
    }

    if (rec.hasMic && micDevIn) {
        AVCaptureSession *micSession = [AVCaptureSession new];
        if ([micSession canAddInput:micDevIn]) [micSession addInput:micDevIn];
        AVCaptureAudioDataOutput *micOut = [AVCaptureAudioDataOutput new];
        micOut.audioSettings = @{
            AVFormatIDKey: @(kAudioFormatLinearPCM),
            AVSampleRateKey: @(48000),
            AVNumberOfChannelsKey: @(2),
            AVChannelLayoutKey: stereoLayoutData,
            AVLinearPCMBitDepthKey: @(32),
            AVLinearPCMIsFloatKey: @YES,
            AVLinearPCMIsBigEndianKey: @NO,
            AVLinearPCMIsNonInterleaved: @NO,
        };
        dispatch_queue_t micQ = dispatch_queue_create("com.melanoxy.noteelus.capture.mic", DISPATCH_QUEUE_SERIAL);
        [micOut setSampleBufferDelegate:rec queue:micQ];
        if ([micSession canAddOutput:micOut]) [micSession addOutput:micOut];
        rec.micSession = micSession;
    }

    BOOL startedStream = NO;
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
        __block NSSet<NSNumber *> *overlayNums = nil;
        ncap_run_on_main_sync(^{
            overlayNums = ncap_collect_capture_overlay_window_numbers_on_main(nil);
        });
        pid_t selfPid = [NSProcessInfo processInfo].processIdentifier;

        dispatch_semaphore_t sem = dispatch_semaphore_create(0);
        __block NSError *scErr = nil;
        __block SCShareableContent *content = nil;
        [SCShareableContent getShareableContentExcludingDesktopWindows:NO onScreenWindowsOnly:YES completionHandler:^(SCShareableContent *sc, NSError *err) {
            content = sc;
            scErr = err;
            dispatch_semaphore_signal(sem);
        }];
        dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, 5 * NSEC_PER_SEC));
        if (content && !scErr) {
            SCContentFilter *filter = nil;
            SCDisplay *pickedDisplay = nil;
            if (windowId > 0) {
                for (SCWindow *win in content.windows) {
                    if (win.windowID == (CGWindowID)windowId) {
                        filter = [[SCContentFilter alloc] initWithDesktopIndependentWindow:win];
                        break;
                    }
                }
            }
            if (!filter) {
                CGRect targetRect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
                double bestArea = -1.0;
                for (SCDisplay *disp in content.displays) {
                    CGRect inter = CGRectIntersection(disp.frame, targetRect);
                    if (!CGRectIsEmpty(inter)) {
                        double area = (double)inter.size.width * (double)inter.size.height;
                        if (area > bestArea) {
                            bestArea = area;
                            pickedDisplay = disp;
                        }
                    }
                }
                if (!pickedDisplay) pickedDisplay = content.displays.firstObject;
                if (pickedDisplay) {
                    rec.targetDisplayId = pickedDisplay.displayID;
                    NSMutableArray<SCWindow *> *excludedWins = [NSMutableArray array];
                    for (SCWindow *win in content.windows) {
                        if ([overlayNums containsObject:@(win.windowID)]) {
                            [excludedWins addObject:win];
                            continue;
                        }
                        if (win.owningApplication.processID == selfPid &&
                            ncap_is_capture_window_title(win.title)) {
                            [excludedWins addObject:win];
                        }
                    }
                    filter = [[SCContentFilter alloc] initWithDisplay:pickedDisplay excludingWindows:excludedWins];
                }
            }
            if (filter) {
                SCStreamConfiguration *cfg = [SCStreamConfiguration new];
                cfg.width = (size_t)targetW;
                cfg.height = (size_t)targetH;
                cfg.minimumFrameInterval = CMTimeMake(1, clampedFps);
                cfg.pixelFormat = kCVPixelFormatType_32BGRA;
                cfg.showsCursor = YES;
                cfg.queueDepth = 5;
                if (windowId == 0 && pickedDisplay) {
                    CGRect targetRect = CGRectMake(x, y, w, h);
                    CGRect rel = CGRectMake(
                        targetRect.origin.x - pickedDisplay.frame.origin.x,
                        targetRect.origin.y - pickedDisplay.frame.origin.y,
                        targetRect.size.width,
                        targetRect.size.height
                    );
                    CGRect bounds = CGRectMake(0, 0, pickedDisplay.frame.size.width, pickedDisplay.frame.size.height);
                    CGRect clamped = CGRectIntersection(rel, bounds);
                    if (!CGRectIsEmpty(clamped)) {
                        cfg.sourceRect = clamped;
                    }
                }
                if (rec.hasSysAudio) {
                    cfg.capturesAudio = YES;
                    cfg.sampleRate = 48000;
                    cfg.channelCount = 2;
                }
                NcapSCOutput *outObj = [NcapSCOutput new];
                outObj.recorder = rec;
                SCStream *stream = [[SCStream alloc] initWithFilter:filter configuration:cfg delegate:outObj];
                NSError *addErr = nil;
                [stream addStreamOutput:outObj type:SCStreamOutputTypeScreen sampleHandlerQueue:rec.writeQueue error:&addErr];
                if (rec.hasSysAudio && !addErr) {
                    [stream addStreamOutput:outObj type:SCStreamOutputTypeAudio sampleHandlerQueue:rec.writeQueue error:&addErr];
                }
                if (!addErr) {
                    dispatch_semaphore_t startSem = dispatch_semaphore_create(0);
                    __block NSError *startErr = nil;
                    [stream startCaptureWithCompletionHandler:^(NSError *err) {
                        startErr = err;
                        dispatch_semaphore_signal(startSem);
                    }];
                    dispatch_semaphore_wait(startSem, dispatch_time(DISPATCH_TIME_NOW, 5 * NSEC_PER_SEC));
                    if (!startErr) {
                        rec.scStream = stream;
                        rec.scOutputDelegate = outObj;
                        startedStream = YES;
                    } else {
                        scErr = startErr;
                    }
                } else {
                    scErr = addErr;
                }
            }
        }
        if (!startedStream && scErr) {
            ncap_write_err(scErr, "ScreenCaptureKit failed", errBuf, errLen);
        }
    }
#endif

    // macOS 11-12 fallback via AVCaptureScreenInput
    if (!startedStream) {
        if (rec.hasSysAudio) {
            [[NSFileManager defaultManager] removeItemAtPath:outPath error:nil];
            NSError *fallbackWriterErr = nil;
            if (!ncap_rec_configure_writer(rec, outUrl, videoSettings, srcAttr, audioSettings, NO, (micDevIn != nil), &fallbackWriterErr)) {
                ncap_write_err(fallbackWriterErr, "Failed to configure AVAssetWriter fallback", errBuf, errLen);
                return 0;
            }
        }
        CGDirectDisplayID pickedDispId = CGMainDisplayID();
        CGRect targetRect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
        uint32_t dispCount = 0;
        if (CGGetActiveDisplayList(0, NULL, &dispCount) == kCGErrorSuccess && dispCount > 0) {
            CGDirectDisplayID *dispIds = (CGDirectDisplayID *)calloc(dispCount, sizeof(CGDirectDisplayID));
            if (dispIds) {
                if (CGGetActiveDisplayList(dispCount, dispIds, &dispCount) == kCGErrorSuccess) {
                    double bestArea = -1.0;
                    for (uint32_t i = 0; i < dispCount; i++) {
                        CGRect db = CGDisplayBounds(dispIds[i]);
                        CGRect inter = CGRectIntersection(db, targetRect);
                        if (!CGRectIsEmpty(inter)) {
                            double area = (double)inter.size.width * (double)inter.size.height;
                            if (area > bestArea) {
                                bestArea = area;
                                pickedDispId = dispIds[i];
                            }
                        }
                    }
                }
                free(dispIds);
            }
        }

        AVCaptureSession *session = [AVCaptureSession new];
        AVCaptureScreenInput *screenIn = [[AVCaptureScreenInput alloc] initWithDisplayID:pickedDispId];
        if (screenIn) {
            screenIn.minFrameDuration = CMTimeMake(1, clampedFps);
            screenIn.capturesMouseClicks = (captureClicks != 0);
            CGRect dispBounds = CGDisplayBounds(pickedDispId);
            CGFloat relX = x - dispBounds.origin.x;
            CGFloat relTop = y - dispBounds.origin.y;
            CGRect localCrop = CGRectMake(relX, dispBounds.size.height - (relTop + h), w, h);
            CGRect dispLocalBounds = CGRectMake(0.0, 0.0, dispBounds.size.width, dispBounds.size.height);
            CGRect clampedCrop = CGRectIntersection(localCrop, dispLocalBounds);
            if (!CGRectIsEmpty(clampedCrop)) {
                screenIn.cropRect = clampedCrop;
            }
            if ([session canAddInput:screenIn]) [session addInput:screenIn];
            AVCaptureVideoDataOutput *vOut = [AVCaptureVideoDataOutput new];
            vOut.videoSettings = @{ (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA) };
            [vOut setSampleBufferDelegate:rec queue:rec.writeQueue];
            if ([session canAddOutput:vOut]) [session addOutput:vOut];
            [session startRunning];
            rec.legacyScreenSession = session;
            startedStream = YES;
        }
    }

    if (!startedStream) {
        return 0;
    }
    if (rec.micSession) [rec.micSession startRunning];

    // Optional click / keystroke monitors + webcam PiP session (never fail recording if denied/missing)
    if (rec.captureClicks || rec.captureKeystrokes || recordCamera) {
        ncap_run_on_main_async(^{
            __weak NcapRecorder *weakRec = rec;
            if (rec.captureClicks) {
                NSEventMask clickMask = NSEventMaskLeftMouseDown | NSEventMaskRightMouseDown;
                rec.clickGlobalMonitor = [NSEvent addGlobalMonitorForEventsMatchingMask:clickMask handler:^(NSEvent *ev) {
                    ncap_record_click_event(weakRec, ev);
                }];
                rec.clickLocalMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:clickMask handler:^NSEvent *(NSEvent *ev) {
                    ncap_record_click_event(weakRec, ev);
                    return ev;
                }];
            }
            if (rec.captureKeystrokes) {
                rec.keyGlobalMonitor = [NSEvent addGlobalMonitorForEventsMatchingMask:NSEventMaskKeyDown handler:^(NSEvent *ev) {
                    ncap_record_key_event(weakRec, ev);
                }];
                rec.keyLocalMonitor = [NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskKeyDown handler:^NSEvent *(NSEvent *ev) {
                    ncap_record_key_event(weakRec, ev);
                    return ev;
                }];
            }
            if (recordCamera) {
                BOOL camAllowed = YES;
                if (@available(macOS 10.14, *)) {
                    AVAuthorizationStatus auth = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeVideo];
                    if (auth == AVAuthorizationStatusNotDetermined) {
                        [AVCaptureDevice requestAccessForMediaType:AVMediaTypeVideo completionHandler:^(BOOL granted) {
                            (void)granted;
                        }];
                        camAllowed = NO;
                    } else {
                        camAllowed = (auth == AVAuthorizationStatusAuthorized);
                    }
                }
                if (camAllowed) {
                    AVCaptureDevice *camDev = [AVCaptureDevice defaultDeviceWithMediaType:AVMediaTypeVideo];
                    NSError *camErr = nil;
                    AVCaptureDeviceInput *camIn = camDev ? [AVCaptureDeviceInput deviceInputWithDevice:camDev error:&camErr] : nil;
                    if (camIn && !camErr) {
                        AVCaptureSession *camSession = [AVCaptureSession new];
                        camSession.sessionPreset = AVCaptureSessionPreset640x480;
                        if ([camSession canAddInput:camIn]) [camSession addInput:camIn];
                        AVCaptureVideoDataOutput *camOut = [AVCaptureVideoDataOutput new];
                        camOut.alwaysDiscardsLateVideoFrames = YES;
                        camOut.videoSettings = @{ (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA) };
                        dispatch_queue_t camQ = dispatch_queue_create("com.melanoxy.noteelus.capture.camera", DISPATCH_QUEUE_SERIAL);
                        [camOut setSampleBufferDelegate:rec queue:camQ];
                        if ([camSession canAddOutput:camOut]) [camSession addOutput:camOut];
                        rec.cameraVideoOutput = camOut;
                        rec.cameraSession = camSession;
                        rec.hasCamera = YES;

                        CGFloat pipSize = 148.0;
                        NSScreen *primary = [NSScreen screens].firstObject;
                        CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
                        CGFloat initCgX = rec.captureRectCg.origin.x + rec.captureRectCg.size.width * rec.cameraNormX;
                        CGFloat initCgY = rec.captureRectCg.origin.y + rec.captureRectCg.size.height * rec.cameraNormY;
                        CGFloat px = initCgX - pipSize * 0.5;
                        CGFloat py = (primaryH - initCgY) - pipSize * 0.5;
                        NcapCameraPreviewPanel *panel = [[NcapCameraPreviewPanel alloc] initWithContentRect:NSMakeRect(px, py, pipSize, pipSize)
                                                                                                  styleMask:(NSWindowStyleMaskBorderless | NSWindowStyleMaskNonactivatingPanel)
                                                                                                    backing:NSBackingStoreBuffered
                                                                                                      defer:NO];
                        panel.title = @"Noteelus Camera Preview";
                        panel.recorder = rec;
                        panel.releasedWhenClosed = NO;
                        panel.floatingPanel = YES;
                        panel.level = NSFloatingWindowLevel + 2;
                        panel.opaque = NO;
                        panel.backgroundColor = [NSColor clearColor];
                        panel.hasShadow = YES;
                        panel.hidesOnDeactivate = NO;
                        panel.collectionBehavior = NSWindowCollectionBehaviorCanJoinAllSpaces | NSWindowCollectionBehaviorFullScreenAuxiliary | NSWindowCollectionBehaviorTransient;
                        NSView *cv = [[NSView alloc] initWithFrame:NSMakeRect(0, 0, pipSize, pipSize)];
                        cv.wantsLayer = YES;
                        cv.layer.cornerRadius = pipSize * 0.5;
                        cv.layer.masksToBounds = YES;
                        cv.layer.borderWidth = 2.0;
                        cv.layer.borderColor = [NSColor colorWithWhite:1.0 alpha:0.92].CGColor;
                        cv.layer.backgroundColor = [NSColor colorWithWhite:0.08 alpha:1.0].CGColor;
                        AVCaptureVideoPreviewLayer *preview = [AVCaptureVideoPreviewLayer layerWithSession:camSession];
                        preview.frame = cv.bounds;
                        preview.videoGravity = AVLayerVideoGravityResizeAspectFill;
                        if (preview.connection && preview.connection.isVideoMirroringSupported) {
                            preview.connection.automaticallyAdjustsVideoMirroring = NO;
                            preview.connection.videoMirrored = YES;
                        }
                        [cv.layer addSublayer:preview];
                        panel.contentView = cv;
                        rec.cameraPreviewPanel = panel;
                        if (!rec.cameraHidden) {
                            [panel orderFrontRegardless];
                        }
                        ncap_refresh_active_recorders_for_overlay_on_main();
                        dispatch_async(camQ, ^{
                            [camSession startRunning];
                        });
                    }
                }
            }
        });
    }

    int64_t handle = 0;
    @synchronized(ncap_recorders_lock()) {
        if (!gRecorders) gRecorders = [NSMutableDictionary dictionary];
        handle = gNextRecHandle++;
        gRecorders[@(handle)] = rec;
    }
    return handle;
}

void ncap_rec_pause(int64_t handle) {
    NcapRecorder *rec = nil;
    @synchronized(ncap_recorders_lock()) {
        rec = gRecorders[@(handle)];
    }
    if (!rec) return;
    dispatch_async(rec.writeQueue, ^{
        if (!rec.paused && !rec.stopping) {
            rec.paused = YES;
            rec.pauseStartedAt = CMClockGetTime(CMClockGetHostTimeClock());
            rec.hasPauseStart = YES;
        }
    });
}

void ncap_rec_resume(int64_t handle) {
    NcapRecorder *rec = nil;
    @synchronized(ncap_recorders_lock()) {
        rec = gRecorders[@(handle)];
    }
    if (!rec) return;
    dispatch_async(rec.writeQueue, ^{
        if (rec.paused && !rec.stopping) {
            if (rec.hasPauseStart) {
                CMTime delta = CMTimeSubtract(CMClockGetTime(CMClockGetHostTimeClock()), rec.pauseStartedAt);
                if (CMTIME_IS_VALID(delta) && CMTimeCompare(delta, kCMTimeZero) > 0) {
                    rec.pauseOffset = CMTimeAdd(rec.pauseOffset, delta);
                }
                rec.hasPauseStart = NO;
            }
            rec.paused = NO;
            if (!rec.started && rec.scStream != nil && rec.prewarmFrame != NULL) {
                CVPixelBufferRef seedBuf = rec.prewarmFrame;
                rec.prewarmFrame = NULL;
                CMTime seedPts = CMClockGetTime(CMClockGetHostTimeClock());
                [rec writePixelBufferOnWriteQueue:seedBuf pts:seedPts];
                CVBufferRelease(seedBuf);
            }
        }
    });
}

void ncap_rec_set_mic_muted(int64_t handle, int32_t muted) {
    NcapRecorder *rec = nil;
    @synchronized(ncap_recorders_lock()) {
        rec = gRecorders[@(handle)];
    }
    if (rec) rec.micMuted = (muted != 0);
}

void ncap_rec_set_camera_hidden(int64_t handle, int32_t hidden) {
    NcapRecorder *rec = nil;
    @synchronized(ncap_recorders_lock()) {
        rec = gRecorders[@(handle)];
    }
    if (!rec) return;
    BOOL hide = (hidden != 0);
    rec.cameraHidden = hide;
    ncap_run_on_main_async(^{
        if (rec.cameraPreviewPanel) {
            if (hide) {
                [rec.cameraPreviewPanel orderOut:nil];
            } else if (!rec.stopping) {
                [rec.cameraPreviewPanel orderFrontRegardless];
            }
        }
    });
}

int32_t ncap_rec_stop(int64_t handle, char *errBuf, int32_t errLen) {
    NcapRecorder *rec = nil;
    @synchronized(ncap_recorders_lock()) {
        rec = gRecorders[@(handle)];
        if (rec) {
            [gRecorders removeObjectForKey:@(handle)];
        }
    }
    if (!rec) return 0;
    rec.stopping = YES;

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
        if (rec.scStream) {
            dispatch_semaphore_t stopSem = dispatch_semaphore_create(0);
            [(SCStream *)rec.scStream stopCaptureWithCompletionHandler:^(NSError *err) {
                dispatch_semaphore_signal(stopSem);
            }];
            dispatch_semaphore_wait(stopSem, dispatch_time(DISPATCH_TIME_NOW, 3 * NSEC_PER_SEC));
            rec.scStream = nil;
        }
    }
#endif
    if (rec.legacyScreenSession) {
        [rec.legacyScreenSession stopRunning];
        rec.legacyScreenSession = nil;
    }
    if (rec.micSession) {
        [rec.micSession stopRunning];
        rec.micSession = nil;
    }
    if (rec.cameraSession) {
        [rec.cameraSession stopRunning];
        rec.cameraSession = nil;
        rec.cameraVideoOutput = nil;
    }
    ncap_run_on_main_sync(^{
        if (rec.clickGlobalMonitor) {
            [NSEvent removeMonitor:rec.clickGlobalMonitor];
            rec.clickGlobalMonitor = nil;
        }
        if (rec.clickLocalMonitor) {
            [NSEvent removeMonitor:rec.clickLocalMonitor];
            rec.clickLocalMonitor = nil;
        }
        if (rec.keyGlobalMonitor) {
            [NSEvent removeMonitor:rec.keyGlobalMonitor];
            rec.keyGlobalMonitor = nil;
        }
        if (rec.keyLocalMonitor) {
            [NSEvent removeMonitor:rec.keyLocalMonitor];
            rec.keyLocalMonitor = nil;
        }
        if (rec.cameraPreviewPanel) {
            [rec.cameraPreviewPanel orderOut:nil];
            [rec.cameraPreviewPanel close];
            rec.cameraPreviewPanel = nil;
        }
    });
    [rec.overlayLock lock];
    if (rec.latestCameraBuffer) {
        CVBufferRelease(rec.latestCameraBuffer);
        rec.latestCameraBuffer = NULL;
    }
    [rec.overlayLock unlock];

    __block BOOL ok = NO;
    __block NSError *stopErr = nil;
    __block const char *fallbackErr = "Failed to finalize MP4";
    dispatch_semaphore_t writeSem = dispatch_semaphore_create(0);
    dispatch_async(rec.writeQueue, ^{
        @try {
            if (rec.prewarmFrame) {
                CVBufferRelease(rec.prewarmFrame);
                rec.prewarmFrame = NULL;
            }
            if (!rec.started || rec.videoFramesWritten == 0) {
                if (rec.writer.status == AVAssetWriterStatusWriting) {
                    [rec.writer cancelWriting];
                }
                stopErr = rec.writer.error ?: rec.streamError;
                fallbackErr = "No video frames captured (check Screen Recording permission)";
                dispatch_semaphore_signal(writeSem);
                return;
            }
            if (rec.writer.status != AVAssetWriterStatusWriting) {
                stopErr = rec.writer.error ?: rec.streamError;
                fallbackErr = "AVAssetWriter failed during recording";
                dispatch_semaphore_signal(writeSem);
                return;
            }
            [rec.videoInput markAsFinished];
            if (rec.sysAudioInput) [rec.sysAudioInput markAsFinished];
            if (rec.micAudioInput) [rec.micAudioInput markAsFinished];
            [rec.writer finishWritingWithCompletionHandler:^{
                ok = (rec.writer.status == AVAssetWriterStatusCompleted);
                if (!ok) {
                    stopErr = rec.writer.error ?: rec.streamError;
                    fallbackErr = "Failed to finalize MP4";
                }
                dispatch_semaphore_signal(writeSem);
            }];
        } @catch (NSException *ex) {
            stopErr = [NSError errorWithDomain:@"com.melanoxy.noteelus.capture"
                                          code:-3
                                      userInfo:@{NSLocalizedDescriptionKey: ex.reason ?: @"Exception while finalizing MP4"}];
            fallbackErr = "Exception while finalizing MP4";
            dispatch_semaphore_signal(writeSem);
        }
    });
    dispatch_semaphore_wait(writeSem, dispatch_time(DISPATCH_TIME_NOW, 10 * NSEC_PER_SEC));
    if (!ok) {
        ncap_write_err(stopErr, fallbackErr, errBuf, errLen);
    }
    return ok ? 1 : 0;
}

// ---- ACTIVE BROWSER TAB ----

static NSString *ncap_run_applescript_string(NSString *source) {
    if (source.length == 0) return nil;
    __block NSString *res = nil;
    ncap_run_on_main_sync(^{
        NSAppleScript *script = [[NSAppleScript alloc] initWithSource:source];
        NSDictionary *err = nil;
        NSAppleEventDescriptor *desc = [script executeAndReturnError:&err];
        if (!err && desc) res = desc.stringValue;
    });
    return res;
}

int32_t ncap_active_browser_tab(char *outUrl, int32_t urlCap, char *outTitle, int32_t titleCap) {
    NSArray<NSString *> *chromiumBrowsers = @[
        @"com.google.Chrome",
        @"company.thebrowser.Browser", // Arc
        @"com.brave.Browser",
        @"com.microsoft.edgemac",
        @"com.vivaldi.Vivaldi",
        @"com.operasoftware.Opera",
    ];
    NSRunningApplication *front = [NSWorkspace sharedWorkspace].frontmostApplication;
    NSString *bundle = front.bundleIdentifier ?: @"";

    NSString *script = nil;
    if ([bundle isEqualToString:@"com.apple.Safari"] || [bundle isEqualToString:@"com.apple.SafariTechnologyPreview"]) {
        script = @"tell application \"Safari\" to if (count of windows) > 0 then (URL of current tab of front window) & \"\n\" & (name of current tab of front window)";
    } else if ([bundle isEqualToString:@"com.kagi.kagimacOS"]) {
        script = @"tell application \"Orion\" to if (count of windows) > 0 then (URL of current tab of front window) & \"\n\" & (name of current tab of front window)";
    } else if ([chromiumBrowsers containsObject:bundle]) {
        NSString *appName = front.localizedName;
        if (appName.length > 0) {
            script = [NSString stringWithFormat:@"tell application \"%@\" to if (count of windows) > 0 then (URL of active tab of front window) & \"\n\" & (title of active tab of front window)", appName];
        }
    }
    if (!script) {
        // Fallback: try running Safari or Chrome or Arc if open
        for (NSRunningApplication *app in [NSWorkspace sharedWorkspace].runningApplications) {
            NSString *b = app.bundleIdentifier ?: @"";
            if ([b isEqualToString:@"company.thebrowser.Browser"]) {
                script = @"tell application \"Arc\" to if (count of windows) > 0 then (URL of active tab of front window) & \"\n\" & (title of active tab of front window)";
                break;
            } else if ([b isEqualToString:@"com.google.Chrome"]) {
                script = @"tell application \"Google Chrome\" to if (count of windows) > 0 then (URL of active tab of front window) & \"\n\" & (title of active tab of front window)";
                break;
            } else if ([b isEqualToString:@"com.apple.Safari"]) {
                script = @"tell application \"Safari\" to if (count of windows) > 0 then (URL of current tab of front window) & \"\n\" & (name of current tab of front window)";
                break;
            }
        }
    }
    if (!script) return 0;
    NSString *output = ncap_run_applescript_string(script);
    if (output.length == 0) return 0;
    NSArray<NSString *> *parts = [output componentsSeparatedByString:@"\n"];
    NSString *url = parts.firstObject ?: @"";
    if (![url hasPrefix:@"http://"] && ![url hasPrefix:@"https://"]) return 0;
    NSString *title = parts.count > 1 ? parts[1] : @"";
    if (outUrl && urlCap > 0) strlcpy(outUrl, url.UTF8String ?: "", (size_t)urlCap);
    if (outTitle && titleCap > 0) strlcpy(outTitle, title.UTF8String ?: "", (size_t)titleCap);
    return 1;
}

// ---- OFFSCREEN WKWEBVIEW SNAPSHOT (ARC EASEL REFRESH) ----

@interface NcapWebClipLoader : NSObject <WKNavigationDelegate>
@property (nonatomic, strong) dispatch_semaphore_t sem;
@property (nonatomic, strong) NSError *loadError;
@end

@implementation NcapWebClipLoader
- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    dispatch_semaphore_signal(self.sem);
}
- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    self.loadError = error;
    dispatch_semaphore_signal(self.sem);
}
- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    self.loadError = error;
    dispatch_semaphore_signal(self.sem);
}
@end

int32_t ncap_webclip_snapshot(
    const char *urlUtf8,
    int32_t vw,
    int32_t vh,
    int32_t scrollY,
    double cropL,
    double cropT,
    double cropW,
    double cropH,
    const char *outPngPath,
    char *outTitle,
    int32_t titleCap,
    char *errBuf,
    int32_t errLen
) {
    if (!urlUtf8 || !outPngPath) return 0;
    NSURL *url = [NSURL URLWithString:[NSString stringWithUTF8String:urlUtf8]];
    if (!url) {
        ncap_write_err(nil, "Invalid URL", errBuf, errLen);
        return 0;
    }
    NSString *pngPath = [NSString stringWithUTF8String:outPngPath];
    int32_t width = vw > 200 ? vw : 1280;
    int32_t height = vh > 200 ? vh : 800;

    __block WKWebView *webView = nil;
    __block NcapWebClipLoader *loader = [NcapWebClipLoader new];
    loader.sem = dispatch_semaphore_create(0);

    ncap_run_on_main_sync(^{
        WKWebViewConfiguration *cfg = [WKWebViewConfiguration new];
        cfg.websiteDataStore = [WKWebsiteDataStore defaultDataStore];
        webView = [[WKWebView alloc] initWithFrame:NSMakeRect(0, 0, width, height) configuration:cfg];
        webView.navigationDelegate = loader;
        [webView loadRequest:[NSURLRequest requestWithURL:url cachePolicy:NSURLRequestReloadIgnoringLocalCacheData timeoutInterval:20.0]];
    });

    long timedOut = dispatch_semaphore_wait(loader.sem, dispatch_time(DISPATCH_TIME_NOW, 20 * NSEC_PER_SEC));
    if (timedOut != 0 || loader.loadError) {
        ncap_write_err(loader.loadError, "Web page load failed or timed out", errBuf, errLen);
        ncap_run_on_main_sync(^{ webView.navigationDelegate = nil; webView = nil; });
        return 0;
    }

    if (scrollY > 0) {
        dispatch_semaphore_t jsSem = dispatch_semaphore_create(0);
        ncap_run_on_main_sync(^{
            NSString *js = [NSString stringWithFormat:@"window.scrollTo(0, %d);", scrollY];
            [webView evaluateJavaScript:js completionHandler:^(id r, NSError *e) { dispatch_semaphore_signal(jsSem); }];
        });
        dispatch_semaphore_wait(jsSem, dispatch_time(DISPATCH_TIME_NOW, 2 * NSEC_PER_SEC));
    }
    // Wait briefly for lazy images / paint
    [NSThread sleepForTimeInterval:0.35];

    dispatch_semaphore_t snapSem = dispatch_semaphore_create(0);
    __block NSImage *snapImg = nil;
    __block NSError *snapErr = nil;
    __block NSString *pageTitle = nil;

    ncap_run_on_main_sync(^{
        pageTitle = webView.title;
        WKSnapshotConfiguration *scfg = [WKSnapshotConfiguration new];
        double cl = fmax(0.0, fmin(1.0, cropL));
        double ct = fmax(0.0, fmin(1.0, cropT));
        double cw = fmax(0.05, fmin(1.0 - cl, cropW));
        double ch = fmax(0.05, fmin(1.0 - ct, cropH));
        scfg.rect = CGRectMake(cl * width, ct * height, cw * width, ch * height);
        [webView takeSnapshotWithConfiguration:scfg completionHandler:^(NSImage *img, NSError *err) {
            snapImg = img;
            snapErr = err;
            dispatch_semaphore_signal(snapSem);
        }];
    });
    dispatch_semaphore_wait(snapSem, dispatch_time(DISPATCH_TIME_NOW, 10 * NSEC_PER_SEC));

    ncap_run_on_main_sync(^{ webView.navigationDelegate = nil; webView = nil; });

    if (!snapImg || snapErr) {
        ncap_write_err(snapErr, "Web snapshot failed", errBuf, errLen);
        return 0;
    }
    if (outTitle && titleCap > 0 && pageTitle.length > 0) {
        strlcpy(outTitle, pageTitle.UTF8String ?: "", (size_t)titleCap);
    }
    CGImageRef cgImg = [snapImg CGImageForProposedRect:NULL context:nil hints:nil];
    NSError *writeErr = nil;
    BOOL ok = ncap_write_cgimage_png(cgImg, pngPath, &writeErr);
    if (!ok) {
        ncap_write_err(writeErr, "Failed to write snapshot PNG", errBuf, errLen);
        return 0;
    }
    return 1;
}

// ---- KEYBOARD LAYOUT / VIRTUAL KEY RESOLUTION ----

static int32_t gAsciiToMacVk[128];
static volatile int32_t gKeyboardLayoutLoaded = 0;
static ncap_void_cb gKeyboardLayoutChangedCb = NULL;
static BOOL gKeyboardObserverInstalled = NO;

static void ncap_refresh_keyboard_layout_on_main(void) {
    int32_t table[128];
    for (int i = 0; i < 128; i++) table[i] = -1;

    TISInputSourceRef source = TISCopyCurrentASCIICapableKeyboardLayoutInputSource();
    if (!source) source = TISCopyCurrentKeyboardLayoutInputSource();
    if (source) {
        CFDataRef layoutData = (CFDataRef)TISGetInputSourceProperty(source, kTISPropertyUnicodeKeyLayoutData);
        if (layoutData) {
            const UCKeyboardLayout *keyboardLayout = (const UCKeyboardLayout *)CFDataGetBytePtr(layoutData);
            if (keyboardLayout) {
                UInt32 kbdType = LMGetKbdType();
                for (uint16_t vk = 0; vk <= 0x32; vk++) {
                    UInt32 deadKeyState = 0;
                    UniChar chars[4] = {0};
                    UniCharCount actualLen = 0;
                    OSStatus status = UCKeyTranslate(
                        keyboardLayout,
                        vk,
                        kUCKeyActionDisplay,
                        0,
                        kbdType,
                        kUCKeyTranslateNoDeadKeysBit,
                        &deadKeyState,
                        4,
                        &actualLen,
                        chars
                    );
                    if (status == noErr && actualLen == 1) {
                        UniChar ch = chars[0];
                        if (ch >= 'a' && ch <= 'z') ch = (UniChar)(ch - ('a' - 'A'));
                        if (ch >= 'A' && ch <= 'Z' && table[ch] < 0) {
                            table[ch] = (int32_t)vk;
                        }
                    }
                }
            }
        }
        CFRelease(source);
    }

    for (int i = 0; i < 128; i++) {
        gAsciiToMacVk[i] = table[i];
    }
    gKeyboardLayoutLoaded = 1;
}

static void ncap_keyboard_layout_notification(
    CFNotificationCenterRef center,
    void *observer,
    CFNotificationName name,
    const void *object,
    CFDictionaryRef userInfo
) {
    ncap_run_on_main_async(^{
        ncap_refresh_keyboard_layout_on_main();
        if (gKeyboardLayoutChangedCb) gKeyboardLayoutChangedCb();
    });
}

void ncap_init_keyboard_layout(ncap_void_cb onChanged) {
    ncap_run_on_main_async(^{
        int32_t wasLoaded = gKeyboardLayoutLoaded;
        gKeyboardLayoutChangedCb = onChanged;
        ncap_refresh_keyboard_layout_on_main();
        if (!gKeyboardObserverInstalled) {
            gKeyboardObserverInstalled = YES;
            CFNotificationCenterAddObserver(
                CFNotificationCenterGetDistributedCenter(),
                &gKeyboardObserverInstalled,
                ncap_keyboard_layout_notification,
                kTISNotifySelectedKeyboardInputSourceChanged,
                NULL,
                CFNotificationSuspensionBehaviorDeliverImmediately
            );
        }
        if (!wasLoaded && gKeyboardLayoutChangedCb) gKeyboardLayoutChangedCb();
    });
}

int32_t ncap_mac_vk_for_ascii(int32_t asciiUpper) {
    if (asciiUpper < 0 || asciiUpper >= 128) return -1;
    if (!gKeyboardLayoutLoaded && [NSThread isMainThread]) {
        ncap_refresh_keyboard_layout_on_main();
    }
    if (!gKeyboardLayoutLoaded) return -1;
    return gAsciiToMacVk[asciiUpper];
}

// ---- LOGIN ITEM (SMAppService, macOS 13+) ----

static _Atomic int32_t gLaunchedAsLoginItem = 0;

static void ncap_check_current_apple_event_for_login(void) {
    NSAppleEventDescriptor *event = [[NSAppleEventManager sharedAppleEventManager] currentAppleEvent];
    if (!event) return;
    if (event.eventID == kAEOpenApplication) {
        NSAppleEventDescriptor *prop = [event paramDescriptorForKeyword:keyAEPropData];
        if (prop && prop.enumCodeValue == keyAELaunchedAsLogInItem) {
            atomic_store(&gLaunchedAsLoginItem, 1);
        }
    }
}

void ncap_install_login_launch_observer(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        [[NSNotificationCenter defaultCenter]
            addObserverForName:NSApplicationDidFinishLaunchingNotification
                        object:nil
                         queue:nil
                    usingBlock:^(__unused NSNotification *note) {
            ncap_check_current_apple_event_for_login();
        }];
    });
    if ([NSThread isMainThread]) {
        ncap_check_current_apple_event_for_login();
    }
}

int32_t ncap_login_item_available(void) {
#if __has_include(<ServiceManagement/ServiceManagement.h>)
    if (@available(macOS 13.0, *)) {
        if (NSClassFromString(@"SMAppService") == nil) return 0;
        NSURL *bundleUrl = [[NSBundle mainBundle] bundleURL];
        NSString *ext = bundleUrl.pathExtension.lowercaseString;
        if ([ext isEqualToString:@"app"]) {
            return 1;
        }
    }
#endif
    return 0;
}

int32_t ncap_login_item_is_enabled(void) {
#if __has_include(<ServiceManagement/ServiceManagement.h>)
    if (@available(macOS 13.0, *)) {
        if (!ncap_login_item_available()) return 0;
        return ([SMAppService mainAppService].status == SMAppServiceStatusEnabled) ? 1 : 0;
    }
#endif
    return 0;
}

int32_t ncap_login_item_set_enabled(int32_t enabled, char *errBuf, int32_t errLen) {
    if (errBuf && errLen > 0) errBuf[0] = '\0';
#if __has_include(<ServiceManagement/ServiceManagement.h>)
    if (@available(macOS 13.0, *)) {
        if (!ncap_login_item_available()) {
            ncap_write_err(nil, "SMAppService requires a packaged .app bundle on macOS 13+", errBuf, errLen);
            return 0;
        }
        SMAppService *service = [SMAppService mainAppService];
        NSError *err = nil;
        if (enabled) {
            if (service.status == SMAppServiceStatusEnabled) return 1;
            BOOL ok = [service registerAndReturnError:&err];
            if (ok || service.status == SMAppServiceStatusEnabled) return 1;
            ncap_write_err(err, "Failed to register SMAppService mainApp", errBuf, errLen);
            return 0;
        } else {
            if (service.status == SMAppServiceStatusNotRegistered) return 1;
            BOOL ok = [service unregisterAndReturnError:&err];
            if (ok || service.status == SMAppServiceStatusNotRegistered) return 1;
            ncap_write_err(err, "Failed to unregister SMAppService mainApp", errBuf, errLen);
            return 0;
        }
    }
#endif
    ncap_write_err(nil, "SMAppService unavailable", errBuf, errLen);
    return 0;
}

int32_t ncap_was_launched_as_login_item(void) {
    if (atomic_load(&gLaunchedAsLoginItem) != 0) return 1;
#if __has_include(<ServiceManagement/ServiceManagement.h>)
    if (@available(macOS 13.0, *)) {
        if (ncap_login_item_available() &&
            [SMAppService mainAppService].status == SMAppServiceStatusEnabled &&
            [[NSProcessInfo processInfo] systemUptime] < 120.0) {
            return 1;
        }
    }
#endif
    return 0;
}

// ---- NATIVE USER NOTIFICATIONS (UNUserNotificationCenter) ----

typedef void (*ncap_notif_click_cb)(const char *payloadJsonUtf8);

static BOOL ncap_notif_bundle_valid(void) {
    NSBundle *bundle = [NSBundle mainBundle];
    if (!bundle) return NO;
    NSString *bundleId = bundle.bundleIdentifier;
    if (bundleId.length == 0) return NO;
    NSString *ext = bundle.bundleURL.pathExtension.lowercaseString;
    return [ext isEqualToString:@"app"];
}

static UNUserNotificationCenter *ncap_notif_center(void) {
    if (!ncap_notif_bundle_valid()) return nil;
    if (NSClassFromString(@"UNUserNotificationCenter") == nil) return nil;
    @try {
        return [UNUserNotificationCenter currentNotificationCenter];
    } @catch (__unused NSException *ex) {
        return nil;
    }
}

static _Atomic int32_t gNotifAuthStatus = -1;

static int32_t ncap_notif_status_from_settings(UNNotificationSettings *settings) {
    if (!settings) return 0;
    switch (settings.authorizationStatus) {
        case UNAuthorizationStatusDenied:
            return 1;
        case UNAuthorizationStatusAuthorized:
            return 2;
        case UNAuthorizationStatusProvisional:
            return 2;
        default:
            return 0;
    }
}

@interface NcapNotificationDelegate : NSObject <UNUserNotificationCenterDelegate>
@end

static NcapNotificationDelegate *gNotifDelegate = nil;
static ncap_notif_click_cb gNotifClickCb = NULL;
static NSString *gPendingClickPayloadJson = nil;

static NcapNotificationDelegate *ncap_notif_ensure_delegate(UNUserNotificationCenter *center) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        gNotifDelegate = [NcapNotificationDelegate new];
    });
    if (center && center.delegate != gNotifDelegate) {
        center.delegate = gNotifDelegate;
    }
    return gNotifDelegate;
}

@implementation NcapNotificationDelegate

- (void)userNotificationCenter:(UNUserNotificationCenter *)center
       willPresentNotification:(UNNotification *)notification
         withCompletionHandler:(void (^)(UNNotificationPresentationOptions options))completionHandler {
    (void)center;
    (void)notification;
    if (!completionHandler) return;
    if (@available(macOS 11.0, *)) {
        completionHandler(UNNotificationPresentationOptionBanner | UNNotificationPresentationOptionList | UNNotificationPresentationOptionSound);
    } else {
        completionHandler(UNNotificationPresentationOptionAlert | UNNotificationPresentationOptionSound);
    }
}

- (void)userNotificationCenter:(UNUserNotificationCenter *)center
didReceiveNotificationResponse:(UNNotificationResponse *)response
         withCompletionHandler:(void (^)(void))completionHandler {
    (void)center;
    @try {
        NSString *actionId = response.actionIdentifier;
        if (![actionId isEqualToString:UNNotificationDismissActionIdentifier]) {
            NSDictionary *userInfo = response.notification.request.content.userInfo;
            id rawPayload = userInfo[@"noteelus_payload"];
            NSString *payload = [rawPayload isKindOfClass:[NSString class]] && ((NSString *)rawPayload).length > 0
                ? (NSString *)rawPayload
                : @"{}";
            NSString *payloadCopy = [payload copy];

            ncap_run_on_main_async(^{
                if (!NSApp) return;
                if ([NSApp activationPolicy] != NSApplicationActivationPolicyRegular) {
                    [NSApp setActivationPolicy:NSApplicationActivationPolicyRegular];
                }
                if (@available(macOS 14.0, *)) {
                    [NSApp activate];
                } else {
                    [NSApp activateIgnoringOtherApps:YES];
                }
            });

            ncap_notif_click_cb cb = NULL;
            @synchronized(gNotifDelegate) {
                cb = gNotifClickCb;
                if (!cb) {
                    gPendingClickPayloadJson = payloadCopy;
                }
            }
            if (cb) {
                dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INTERACTIVE, 0), ^{
                    const char *utf8 = payloadCopy.UTF8String ?: "{}";
                    cb(utf8);
                });
            }
        }
    } @finally {
        if (completionHandler) {
            completionHandler();
        }
    }
}

@end

int32_t ncap_notif_available(void) {
    return ncap_notif_center() != nil ? 1 : 0;
}

void ncap_notif_install(ncap_notif_click_cb cb) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center) return;
    NcapNotificationDelegate *delegate = ncap_notif_ensure_delegate(center);
    [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        atomic_store(&gNotifAuthStatus, ncap_notif_status_from_settings(settings));
    }];
    NSString *pendingToFlush = nil;
    @synchronized(delegate) {
        gNotifClickCb = cb;
        if (cb != NULL && gPendingClickPayloadJson != nil) {
            pendingToFlush = gPendingClickPayloadJson;
            gPendingClickPayloadJson = nil;
        }
    }
    if (cb != NULL && pendingToFlush != nil) {
        dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INTERACTIVE, 0), ^{
            const char *utf8 = pendingToFlush.UTF8String ?: "{}";
            cb(utf8);
        });
    }
}

int32_t ncap_notif_auth_status(void) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center) return -1;
    int32_t cached = atomic_load(&gNotifAuthStatus);
    if (cached >= 0) return cached;
    if ([NSThread isMainThread]) {
        [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
            atomic_store(&gNotifAuthStatus, ncap_notif_status_from_settings(settings));
        }];
        return 0;
    }
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    __block int32_t resolved = 0;
    [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        resolved = ncap_notif_status_from_settings(settings);
        atomic_store(&gNotifAuthStatus, resolved);
        dispatch_semaphore_signal(sem);
    }];
    dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, (int64_t)(300 * NSEC_PER_MSEC)));
    int32_t latest = atomic_load(&gNotifAuthStatus);
    return latest >= 0 ? latest : 0;
}

void ncap_notif_request_auth(void) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center) return;
    ncap_notif_ensure_delegate(center);
    [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        int32_t status = ncap_notif_status_from_settings(settings);
        atomic_store(&gNotifAuthStatus, status);
        if (settings.authorizationStatus == UNAuthorizationStatusNotDetermined) {
            UNAuthorizationOptions opts = UNAuthorizationOptionAlert | UNAuthorizationOptionSound | UNAuthorizationOptionBadge;
            [center requestAuthorizationWithOptions:opts completionHandler:^(BOOL granted, __unused NSError *err) {
                atomic_store(&gNotifAuthStatus, granted ? 2 : 1);
            }];
        }
    }];
}

static UNMutableNotificationContent *ncap_notif_build_content(
    NSString *title,
    NSString *subtitle,
    NSString *body,
    NSString *threadId,
    NSString *payload,
    BOOL playSound
) {
    UNMutableNotificationContent *content = [UNMutableNotificationContent new];
    content.title = title ?: @"";
    if (subtitle.length > 0) {
        content.subtitle = subtitle;
    }
    content.body = body ?: @"";
    if (threadId.length > 0) {
        content.threadIdentifier = threadId;
    }
    if (playSound) {
        content.sound = [UNNotificationSound defaultSound];
    }
    if (payload.length > 0) {
        content.userInfo = @{@"noteelus_payload": payload};
    }
    if (@available(macOS 12.0, *)) {
        content.interruptionLevel = UNNotificationInterruptionLevelActive;
    }
    return content;
}

int32_t ncap_notif_deliver(
    const char *identifierUtf8,
    const char *titleUtf8,
    const char *subtitleUtf8,
    const char *bodyUtf8,
    const char *threadIdUtf8,
    const char *payloadJsonUtf8,
    int32_t playSound,
    double delaySeconds
) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center) return 0;
    ncap_notif_ensure_delegate(center);

    NSString *identifier = (identifierUtf8 && identifierUtf8[0] != '\0')
        ? [NSString stringWithUTF8String:identifierUtf8]
        : [[NSUUID UUID] UUIDString];
    NSString *title = titleUtf8 ? [NSString stringWithUTF8String:titleUtf8] : @"";
    NSString *subtitle = subtitleUtf8 ? [NSString stringWithUTF8String:subtitleUtf8] : @"";
    NSString *body = bodyUtf8 ? [NSString stringWithUTF8String:bodyUtf8] : @"";
    NSString *threadId = threadIdUtf8 ? [NSString stringWithUTF8String:threadIdUtf8] : @"";
    NSString *payload = payloadJsonUtf8 ? [NSString stringWithUTF8String:payloadJsonUtf8] : @"";

    UNMutableNotificationContent *content = ncap_notif_build_content(
        title, subtitle, body, threadId, payload, playSound != 0
    );
    UNNotificationTrigger *trigger = (delaySeconds > 0.0)
        ? [UNTimeIntervalNotificationTrigger triggerWithTimeInterval:delaySeconds repeats:NO]
        : nil;
    UNNotificationRequest *req = [UNNotificationRequest requestWithIdentifier:identifier
                                                                      content:content
                                                                      trigger:trigger];

    [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        int32_t status = ncap_notif_status_from_settings(settings);
        atomic_store(&gNotifAuthStatus, status);
        if (status == 2) {
            [center addNotificationRequest:req withCompletionHandler:nil];
        } else if (settings.authorizationStatus == UNAuthorizationStatusNotDetermined) {
            UNAuthorizationOptions opts = UNAuthorizationOptionAlert | UNAuthorizationOptionSound | UNAuthorizationOptionBadge;
            [center requestAuthorizationWithOptions:opts completionHandler:^(BOOL granted, __unused NSError *err) {
                atomic_store(&gNotifAuthStatus, granted ? 2 : 1);
                if (granted) {
                    [center addNotificationRequest:req withCompletionHandler:nil];
                }
            }];
        }
    }];
    return atomic_load(&gNotifAuthStatus) != 1 ? 1 : 0;
}

void ncap_notif_remove_pending_ids(const char *idsNewlineUtf8) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center || !idsNewlineUtf8) return;
    NSString *raw = [NSString stringWithUTF8String:idsNewlineUtf8];
    if (raw.length == 0) return;
    NSMutableArray<NSString *> *ids = [NSMutableArray array];
    for (NSString *line in [raw componentsSeparatedByCharactersInSet:[NSCharacterSet newlineCharacterSet]]) {
        if (line.length > 0) {
            [ids addObject:line];
        }
    }
    if (ids.count > 0) {
        [center removePendingNotificationRequestsWithIdentifiers:ids];
    }
}

void ncap_notif_remove_pending_with_prefix(const char *prefixUtf8) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center || !prefixUtf8) return;
    NSString *prefix = [NSString stringWithUTF8String:prefixUtf8];
    if (prefix.length == 0) return;
    [center getPendingNotificationRequestsWithCompletionHandler:^(NSArray<UNNotificationRequest *> *requests) {
        NSMutableArray<NSString *> *ids = [NSMutableArray array];
        for (UNNotificationRequest *req in requests) {
            if ([req.identifier hasPrefix:prefix]) {
                [ids addObject:req.identifier];
            }
        }
        if (ids.count > 0) {
            [center removePendingNotificationRequestsWithIdentifiers:ids];
        }
    }];
}

int32_t ncap_notif_sync_scheduled(const char *prefixUtf8, const char *itemsJsonUtf8) {
    UNUserNotificationCenter *center = ncap_notif_center();
    if (!center || !prefixUtf8) return 0;
    ncap_notif_ensure_delegate(center);

    NSString *prefix = [NSString stringWithUTF8String:prefixUtf8];
    if (prefix.length == 0) return 0;

    NSArray *parsedItems = @[];
    if (itemsJsonUtf8 && itemsJsonUtf8[0] != '\0') {
        NSString *jsonStr = [NSString stringWithUTF8String:itemsJsonUtf8];
        NSData *jsonData = [jsonStr dataUsingEncoding:NSUTF8StringEncoding];
        if (jsonData) {
            id obj = [NSJSONSerialization JSONObjectWithData:jsonData options:0 error:nil];
            if ([obj isKindOfClass:[NSArray class]]) {
                parsedItems = (NSArray *)obj;
            }
        }
    }
    NSArray *itemsCopy = [parsedItems copy];

    void (^replacePending)(BOOL) = ^(BOOL authorizedToAdd) {
        [center getPendingNotificationRequestsWithCompletionHandler:^(NSArray<UNNotificationRequest *> *requests) {
            NSMutableArray<NSString *> *staleIds = [NSMutableArray array];
            for (UNNotificationRequest *req in requests) {
                if ([req.identifier hasPrefix:prefix]) {
                    [staleIds addObject:req.identifier];
                }
            }
            if (staleIds.count > 0) {
                [center removePendingNotificationRequestsWithIdentifiers:staleIds];
            }
            if (!authorizedToAdd || itemsCopy.count == 0) return;
            for (id entry in itemsCopy) {
                if (![entry isKindOfClass:[NSDictionary class]]) continue;
                NSDictionary *dict = (NSDictionary *)entry;
                id rawId = dict[@"id"];
                id rawTitle = dict[@"title"];
                id rawSubtitle = dict[@"subtitle"];
                id rawBody = dict[@"body"];
                id rawThreadId = dict[@"threadId"];
                id rawPayload = dict[@"payload"];
                id rawDelay = dict[@"delaySec"];
                id rawSound = dict[@"sound"];

                NSString *reqId = [rawId isKindOfClass:[NSString class]] ? (NSString *)rawId : @"";
                if (reqId.length == 0) continue;
                double delaySec = [rawDelay respondsToSelector:@selector(doubleValue)] ? [rawDelay doubleValue] : 0.0;
                if (delaySec <= 0.0) continue;

                NSString *title = [rawTitle isKindOfClass:[NSString class]] ? (NSString *)rawTitle : @"";
                NSString *subtitle = [rawSubtitle isKindOfClass:[NSString class]] ? (NSString *)rawSubtitle : @"";
                NSString *body = [rawBody isKindOfClass:[NSString class]] ? (NSString *)rawBody : @"";
                NSString *threadId = [rawThreadId isKindOfClass:[NSString class]] ? (NSString *)rawThreadId : @"";
                NSString *payload = [rawPayload isKindOfClass:[NSString class]] ? (NSString *)rawPayload : @"";
                BOOL playSound = [rawSound respondsToSelector:@selector(boolValue)] ? [rawSound boolValue] : NO;

                UNMutableNotificationContent *content = ncap_notif_build_content(
                    title, subtitle, body, threadId, payload, playSound
                );
                UNTimeIntervalNotificationTrigger *trigger =
                    [UNTimeIntervalNotificationTrigger triggerWithTimeInterval:delaySec repeats:NO];
                UNNotificationRequest *req = [UNNotificationRequest requestWithIdentifier:reqId
                                                                                  content:content
                                                                                  trigger:trigger];
                [center addNotificationRequest:req withCompletionHandler:nil];
            }
        }];
    };

    [center getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        int32_t status = ncap_notif_status_from_settings(settings);
        atomic_store(&gNotifAuthStatus, status);
        if (settings.authorizationStatus == UNAuthorizationStatusNotDetermined && itemsCopy.count > 0) {
            UNAuthorizationOptions opts = UNAuthorizationOptionAlert | UNAuthorizationOptionSound | UNAuthorizationOptionBadge;
            [center requestAuthorizationWithOptions:opts completionHandler:^(BOOL granted, __unused NSError *err) {
                atomic_store(&gNotifAuthStatus, granted ? 2 : 1);
                replacePending(granted);
            }];
        } else {
            replacePending(status == 2);
        }
    }];
    return 1;
}

#pragma clang diagnostic pop
