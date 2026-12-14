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
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
#import <ScreenCaptureKit/ScreenCaptureKit.h>
#endif
#include <math.h>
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

static BOOL ncap_write_cgimage_png(CGImageRef cgImage, NSString *path, NSError **outErr) {
    if (!cgImage || path.length == 0) return NO;
    NSBitmapImageRep *rep = [[NSBitmapImageRep alloc] initWithCGImage:cgImage];
    NSData *png = [rep representationUsingType:NSBitmapImageFileTypePNG properties:@{}];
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
        NSImage *img = [[NSImage alloc] initWithData:pngData];
        NSData *tiffData = img ? [img TIFFRepresentation] : nil;
        if (tiffData) {
            [item setData:tiffData forType:NSPasteboardTypeTIFF];
        }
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

static BOOL ncap_is_capture_window_title(NSString *title) {
    if (title.length == 0) return NO;
    if ([title hasPrefix:@"Noteelus Sélection"]) return YES;
    static NSSet<NSString *> *captureTitles = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        captureTitles = [NSSet setWithObjects:
            @"Noteelus Tray",
            @"Noteelus Sélection",
            @"Aperçu capture",
            @"Noteelus Toast",
            @"Enregistrement Noteelus",
            @"Capture texte Noteelus",
            @"Noteelus Presse-papiers",
            @"Éditer la vidéo",
            @"Annoter la capture",
            @"Aperçu presse-papiers",
            @"Aperçu presse-papiers étendu",
            @"Noteelus Webclip",
            @"Noteelus Scroll Capture",
            nil
        ];
    });
    return [captureTitles containsObject:title];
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

void ncap_begin_background_capture(void) {
    ncap_run_on_main_async(^{
        gBgSessionGen++;
        if (!gHiddenMainWindows) {
            gHiddenMainWindows = [NSMutableArray array];
        }
        for (NSWindow *win in [NSApp windows]) {
            if (!win.isVisible || win.isMiniaturized) continue;
            NSString *cls = NSStringFromClass([win class]);
            if (![cls containsString:@"AWTWindow"]) continue;
            if (ncap_is_capture_window_title(win.title)) continue;
            if (![gHiddenMainWindows containsObject:win]) {
                [gHiddenMainWindows addObject:win];
            }
            [win orderOut:nil];
        }
    });
}

void ncap_reactivate_prev_front_app(void) {
    ncap_run_on_main_async(^{
        if (gPrevFrontAppPid > 0 && gPrevFrontAppPid != getpid()) {
            NSRunningApplication *curFront = [NSWorkspace sharedWorkspace].frontmostApplication;
            if (curFront && curFront.processIdentifier == getpid()) {
                NSRunningApplication *prevApp = [NSRunningApplication runningApplicationWithProcessIdentifier:gPrevFrontAppPid];
                [prevApp activateWithOptions:0];
            }
        }
    });
}

void ncap_end_background_capture(int32_t restorePrevApp) {
    ncap_run_on_main_async(^{
        uint64_t gen = ++gBgSessionGen;
        void (^restoreNow)(void) = ^{
            if (!gHiddenMainWindows) return;
            NSArray<NSWindow *> *toRestore = [gHiddenMainWindows copy];
            [gHiddenMainWindows removeAllObjects];
            for (NSWindow *win in toRestore) {
                if (!win.isVisible && !win.isMiniaturized) {
                    [win orderBack:nil];
                }
            }
        };
        if (restorePrevApp != 0 && gPrevFrontAppPid > 0 && gPrevFrontAppPid != getpid()) {
            NSRunningApplication *curFront = [NSWorkspace sharedWorkspace].frontmostApplication;
            if (curFront && curFront.processIdentifier == getpid()) {
                NSRunningApplication *prevApp = [NSRunningApplication runningApplicationWithProcessIdentifier:gPrevFrontAppPid];
                [prevApp activateWithOptions:0];
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(80 * NSEC_PER_MSEC)), dispatch_get_main_queue(), ^{
                    if (gBgSessionGen == gen) {
                        restoreNow();
                    }
                });
                return;
            }
        }
        restoreNow();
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

void ncap_configure_overlay_window(const char *windowTitleUtf8, int32_t levelKind) {
    if (!windowTitleUtf8) return;
    NSString *target = [NSString stringWithUTF8String:windowTitleUtf8];
    if (target.length == 0) return;
    ncap_run_on_main_async(^{
        NSInteger targetLevel = (levelKind == 1) ? NSScreenSaverWindowLevel : NSStatusWindowLevel;
        NSWindowCollectionBehavior behavior =
            NSWindowCollectionBehaviorCanJoinAllSpaces |
            NSWindowCollectionBehaviorFullScreenAuxiliary |
            NSWindowCollectionBehaviorTransient;
        for (NSWindow *win in [NSApp windows]) {
            if ([win.title isEqualToString:target]) {
                win.collectionBehavior = behavior;
                win.hidesOnDeactivate = NO;
                win.acceptsMouseMovedEvents = YES;
                win.level = targetLevel;
                [win orderFrontRegardless];
            }
        }
    });
}

void ncap_configure_screen_overlay_window(const char *windowTitleUtf8, double x, double y, double w, double h) {
    if (!windowTitleUtf8) return;
    NSString *target = [NSString stringWithUTF8String:windowTitleUtf8];
    if (target.length == 0) return;
    ncap_run_on_main_async(^{
        NSWindowCollectionBehavior behavior =
            NSWindowCollectionBehaviorCanJoinAllSpaces |
            NSWindowCollectionBehaviorFullScreenAuxiliary |
            NSWindowCollectionBehaviorTransient;
        NSScreen *primary = [NSScreen screens].firstObject;
        CGFloat primaryH = primary ? primary.frame.size.height : 1080.0;
        NSRect exactFrame = NSMakeRect(x, primaryH - (y + h), fmax(1.0, w), fmax(1.0, h));
        for (NSWindow *win in [NSApp windows]) {
            if ([win.title isEqualToString:target]) {
                win.collectionBehavior = behavior;
                win.hidesOnDeactivate = NO;
                win.level = NSScreenSaverWindowLevel;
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
    NSMutableArray *items = [NSMutableArray array];
    pid_t selfPid = [NSProcessInfo processInfo].processIdentifier;
    NSArray *arr = (__bridge_transfer NSArray *)list;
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
        [items addObject:@{
            @"id": wid ?: @0,
            @"owner": owner,
            @"title": name,
            @"x": @((int)llround(rect.origin.x)),
            @"y": @((int)llround(rect.origin.y)),
            @"w": @((int)llround(rect.size.width)),
            @"h": @((int)llround(rect.size.height)),
        }];
    }
    NSData *json = [NSJSONSerialization dataWithJSONObject:items options:0 error:nil];
    if (!json) {
        strlcpy(outJson, "[]", (size_t)outCap);
        return 1;
    }
    NSString *str = [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding];
    if (!str || !str.UTF8String) {
        strlcpy(outJson, "[]", (size_t)outCap);
        return 1;
    }
    strlcpy(outJson, str.UTF8String, (size_t)outCap);
    return 1;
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
    if (windowId > 0) {
        cgImg = CGWindowListCreateImage(
            CGRectNull,
            kCGWindowListOptionIncludingWindow,
            (CGWindowID)windowId,
            kCGWindowImageBoundsIgnoreFraming | kCGWindowImageBestResolution
        );
    } else {
        CGRect rect = CGRectMake(x, y, fmax(1.0, w), fmax(1.0, h));
        cgImg = CGWindowListCreateImage(
            rect,
            kCGWindowListOptionOnScreenOnly,
            kCGNullWindowID,
            kCGWindowImageBestResolution
        );
    }
    if (!cgImg) {
        ncap_write_err(nil, "Screen capture denied or returned null image", errBuf, errLen);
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
    CGImageRef cgImg = CGWindowListCreateImage(
        rect,
        kCGWindowListOptionOnScreenOnly,
        kCGNullWindowID,
        kCGWindowImageNominalResolution
    );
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
        kCGImageAlphaPremultipliedFirst | kCGBitmapByteOrder32Little
    );
    CGColorSpaceRelease(cs);
    if (!ctx) {
        CGImageRelease(cgImg);
        return 0;
    }
    CGContextDrawImage(ctx, CGRectMake(0, 0, iw, ih), cgImg);
    CGContextRelease(ctx);
    CGImageRelease(cgImg);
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
    CGWindowImageOption opts = bestResolution ? kCGWindowImageBestResolution : kCGWindowImageNominalResolution;
    CGImageRef cgImg = CGWindowListCreateImage(
        rect,
        kCGWindowListOptionOnScreenOnly,
        kCGNullWindowID,
        opts
    );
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

int32_t ncap_ocr_png(const char *pngPath, char *outUtf8, int32_t outCap, char *errBuf, int32_t errLen) {
    if (!pngPath || !outUtf8 || outCap <= 1) return 0;
    NSString *path = [NSString stringWithUTF8String:pngPath];
    NSURL *url = [NSURL fileURLWithPath:path];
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
    req.recognitionLevel = VNRequestTextRecognitionLevelAccurate;
    req.usesLanguageCorrection = YES;
    req.recognitionLanguages = @[@"fr-FR", @"en-US"];

    VNImageRequestHandler *handler = [[VNImageRequestHandler alloc] initWithURL:url options:@{}];
    BOOL performed = [handler performRequests:@[req] error:&reqErr];
    if (!performed || reqErr) {
        ncap_write_err(reqErr, "Vision OCR failed", errBuf, errLen);
        return 0;
    }
    NSString *joined = [lines componentsJoinedByString:@"\n"];
    const char *utf8 = joined.UTF8String ?: "";
    strlcpy(outUtf8, utf8, (size_t)outCap);
    return 1;
}

// ---- VIDEO + AUDIO RECORDING ----

@interface NcapRecorder : NSObject <AVCaptureAudioDataOutputSampleBufferDelegate, AVCaptureVideoDataOutputSampleBufferDelegate>
@property (nonatomic, strong) AVAssetWriter *writer;
@property (nonatomic, strong) AVAssetWriterInput *videoInput;
@property (nonatomic, strong) AVAssetWriterInputPixelBufferAdaptor *videoAdaptor;
@property (nonatomic, strong) AVAssetWriterInput *sysAudioInput;
@property (nonatomic, strong) AVAssetWriterInput *micAudioInput;
@property (nonatomic, strong) dispatch_queue_t writeQueue;
@property (nonatomic, strong) AVCaptureSession *micSession;
@property (nonatomic, strong) AVCaptureSession *legacyScreenSession;
@property (nonatomic, strong) id scStream; // SCStream on macOS 13+
@property (nonatomic, strong) id scOutputDelegate;
@property (nonatomic, assign) BOOL started;
@property (nonatomic, assign) BOOL paused;
@property (nonatomic, assign) BOOL micMuted;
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
@property (nonatomic, copy) NSString *outputPath;
@end

#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
API_AVAILABLE(macos(13.0))
@interface NcapSCOutput : NSObject <SCStreamOutput, SCStreamDelegate>
@property (nonatomic, weak) NcapRecorder *recorder;
@end
#endif

@implementation NcapRecorder

- (void)appendVideoSample:(CMSampleBufferRef)sampleBuffer {
    if (!sampleBuffer || !CMSampleBufferDataIsReady(sampleBuffer)) return;
    CVImageBufferRef imgBuf = CMSampleBufferGetImageBuffer(sampleBuffer);
    if (!imgBuf) return;
    CMTime rawPts = CMSampleBufferGetPresentationTimeStamp(sampleBuffer);
    if (!CMTIME_IS_VALID(rawPts) || CMTIME_IS_INDEFINITE(rawPts)) return;

    CVBufferRetain(imgBuf);
    dispatch_async(self.writeQueue, ^{
        @try {
            if (self.stopping || self.paused) return;
            CMTime pts = CMTimeSubtract(rawPts, self.pauseOffset);
            if (!CMTIME_IS_VALID(pts) || CMTIME_IS_INDEFINITE(pts)) return;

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

            BOOL ok = NO;
            if (self.videoAdaptor) {
                ok = [self.videoAdaptor appendPixelBuffer:(CVPixelBufferRef)imgBuf withPresentationTime:pts];
            } else {
                ok = [self.videoInput appendSampleBuffer:sampleBuffer];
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
    if ([output isKindOfClass:[AVCaptureVideoDataOutput class]]) {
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

static int32_t ncap_even_int(double v, int32_t minVal) {
    int32_t i = (int32_t)llround(v);
    if (i < minVal) i = minVal;
    if ((i % 2) != 0) i += 1;
    return i;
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
    char *errBuf,
    int32_t errLen
) {
    if (!outMp4Path) return 0;
    NSString *outPath = [NSString stringWithUTF8String:outMp4Path];
    [[NSFileManager defaultManager] removeItemAtPath:outPath error:nil];
    NSURL *outUrl = [NSURL fileURLWithPath:outPath];

    NSError *writerErr = nil;
    AVAssetWriter *writer = [AVAssetWriter assetWriterWithURL:outUrl fileType:AVFileTypeMPEG4 error:&writerErr];
    if (!writer || writerErr) {
        ncap_write_err(writerErr, "Failed to create AVAssetWriter", errBuf, errLen);
        return 0;
    }

    int32_t targetW = ncap_even_int(w, 64);
    int32_t targetH = ncap_even_int(h, 64);
    int32_t clampedFps = fps > 0 ? fps : 30;
    int64_t bitrate = (int64_t)targetW * (int64_t)targetH * 6LL;
    if (bitrate < 1000000LL) bitrate = 1000000LL;
    if (bitrate > 25000000LL) bitrate = 25000000LL;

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
    AVAssetWriterInput *vIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeVideo outputSettings:videoSettings];
    vIn.expectsMediaDataInRealTime = YES;
    NSDictionary *srcAttr = @{
        (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA),
        (id)kCVPixelBufferWidthKey: @(targetW),
        (id)kCVPixelBufferHeightKey: @(targetH),
    };
    AVAssetWriterInputPixelBufferAdaptor *vAdaptor = [AVAssetWriterInputPixelBufferAdaptor
        assetWriterInputPixelBufferAdaptorWithAssetWriterInput:vIn
                                   sourcePixelBufferAttributes:srcAttr];
    if ([writer canAddInput:vIn]) [writer addInput:vIn];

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
    rec.writer = writer;
    rec.videoInput = vIn;
    rec.videoAdaptor = vAdaptor;
    rec.outputPath = outPath;
    rec.writeQueue = dispatch_queue_create("com.melanoxy.noteelus.capture.write", DISPATCH_QUEUE_SERIAL);
    rec.pauseOffset = kCMTimeZero;

    BOOL canSystemAudio = NO;
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
        canSystemAudio = (captureSystemAudio != 0);
    }
#endif
    if (canSystemAudio) {
        AVAssetWriterInput *sysIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeAudio outputSettings:audioSettings];
        sysIn.expectsMediaDataInRealTime = YES;
        if ([writer canAddInput:sysIn]) {
            [writer addInput:sysIn];
            rec.sysAudioInput = sysIn;
            rec.hasSysAudio = YES;
        }
    }

    if (captureMic) {
        AVAuthorizationStatus micAuth = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeAudio];
        if (micAuth == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:AVMediaTypeAudio completionHandler:^(BOOL granted) {}];
        }
        if (micAuth == AVAuthorizationStatusAuthorized) {
            AVCaptureDevice *micDev = [AVCaptureDevice defaultDeviceWithMediaType:AVMediaTypeAudio];
            if (micDev) {
                NSError *micErr = nil;
                AVCaptureDeviceInput *micDevIn = [AVCaptureDeviceInput deviceInputWithDevice:micDev error:&micErr];
                if (micDevIn && !micErr) {
                    AVAssetWriterInput *micIn = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeAudio outputSettings:audioSettings];
                    micIn.expectsMediaDataInRealTime = YES;
                    if ([writer canAddInput:micIn]) {
                        [writer addInput:micIn];
                        rec.micAudioInput = micIn;
                        rec.hasMic = YES;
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
                }
            }
        }
    }

    BOOL startedStream = NO;
#if __has_include(<ScreenCaptureKit/ScreenCaptureKit.h>)
    if (@available(macOS 13.0, *)) {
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
                CGRect targetRect = CGRectMake(x, y, w, h);
                pickedDisplay = content.displays.firstObject;
                for (SCDisplay *disp in content.displays) {
                    if (CGRectIntersectsRect(disp.frame, targetRect)) {
                        pickedDisplay = disp;
                        break;
                    }
                }
                if (pickedDisplay) {
                    filter = [[SCContentFilter alloc] initWithDisplay:pickedDisplay excludingWindows:@[]];
                }
            }
            if (filter) {
                SCStreamConfiguration *cfg = [SCStreamConfiguration new];
                cfg.width = (size_t)targetW;
                cfg.height = (size_t)targetH;
                cfg.minimumFrameInterval = CMTimeMake(1, clampedFps);
                cfg.pixelFormat = kCVPixelFormatType_32BGRA;
                cfg.showsCursor = YES;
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
        AVCaptureSession *session = [AVCaptureSession new];
        AVCaptureScreenInput *screenIn = [[AVCaptureScreenInput alloc] initWithDisplayID:CGMainDisplayID()];
        if (screenIn) {
            screenIn.minFrameDuration = CMTimeMake(1, clampedFps);
            screenIn.capturesMouseClicks = YES;
            CGFloat mainH = CGDisplayBounds(CGMainDisplayID()).size.height;
            screenIn.cropRect = CGRectMake(x, mainH - (y + h), w, h);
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

    if (!gRecorders) gRecorders = [NSMutableDictionary dictionary];
    int64_t handle = gNextRecHandle++;
    gRecorders[@(handle)] = rec;
    return handle;
}

void ncap_rec_pause(int64_t handle) {
    NcapRecorder *rec = gRecorders[@(handle)];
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
    NcapRecorder *rec = gRecorders[@(handle)];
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
        }
    });
}

void ncap_rec_set_mic_muted(int64_t handle, int32_t muted) {
    NcapRecorder *rec = gRecorders[@(handle)];
    if (rec) rec.micMuted = (muted != 0);
}

int32_t ncap_rec_stop(int64_t handle, char *errBuf, int32_t errLen) {
    NcapRecorder *rec = gRecorders[@(handle)];
    if (!rec) return 0;
    [gRecorders removeObjectForKey:@(handle)];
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

    __block BOOL ok = NO;
    __block NSError *stopErr = nil;
    __block const char *fallbackErr = "Failed to finalize MP4";
    dispatch_semaphore_t writeSem = dispatch_semaphore_create(0);
    dispatch_async(rec.writeQueue, ^{
        @try {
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

#pragma clang diagnostic pop
