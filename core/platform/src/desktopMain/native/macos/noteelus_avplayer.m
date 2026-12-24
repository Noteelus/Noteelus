#import <Foundation/Foundation.h>
#import <AVFoundation/AVFoundation.h>
#import <CoreMedia/CoreMedia.h>
#import <CoreVideo/CoreVideo.h>
#import <CoreGraphics/CoreGraphics.h>
#import <CoreImage/CoreImage.h>
#import <QuartzCore/QuartzCore.h>
#import <CoreText/CoreText.h>
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"

typedef struct {
    uint8_t *bytes;
    int32_t byteSize;
} NavPosterBuffer;

static void nav_write_err(NSError *error, const char *fallback, char *errBuf, int32_t errBufLen) {
    if (!errBuf || errBufLen <= 0) return;
    const char *msg = fallback ? fallback : "AVFoundation error";
    if (error) {
        NSString *desc = error.localizedDescription.length > 0
            ? error.localizedDescription
            : [NSString stringWithUTF8String:msg];
        NSString *formatted = error.domain.length > 0
            ? [NSString stringWithFormat:@"[%@:%ld] %@", error.domain, (long)error.code, desc]
            : desc;
        const char *utf8 = formatted.UTF8String;
        if (utf8) msg = utf8;
    }
    strlcpy(errBuf, msg, (size_t)errBufLen);
}

static NSURL *nav_url_from_utf8(const char *urlUtf8) {
    if (!urlUtf8) return nil;
    NSString *str = [NSString stringWithUTF8String:urlUtf8];
    if (!str || str.length == 0) return nil;
    if ([str hasPrefix:@"http://"] || [str hasPrefix:@"https://"] || [str hasPrefix:@"file://"]) {
        return [NSURL URLWithString:str];
    }
    return [NSURL fileURLWithPath:str];
}

static CGColorSpaceRef nav_srgb_colorspace(void) {
    static CGColorSpaceRef cs = NULL;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        cs = CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
        if (!cs) cs = CGColorSpaceCreateDeviceRGB();
    });
    return cs;
}

static int32_t nav_quarter_turn_degrees(CGAffineTransform t) {
    double deg = atan2((double)t.b, (double)t.a) * (180.0 / M_PI);
    int32_t rounded = (int32_t)llround(deg);
    int32_t snapped = ((rounded % 360) + 360 + 45) / 90 * 90;
    return snapped % 360;
}

static void nav_display_dimensions(AVAsset *asset, int32_t *outW, int32_t *outH, int32_t *outTurnDeg) {
    int32_t w = 0;
    int32_t h = 0;
    int32_t turn = 0;
    NSArray<AVAssetTrack *> *tracks = [asset tracksWithMediaType:AVMediaTypeVideo];
    if (tracks.count > 0) {
        AVAssetTrack *track = tracks.firstObject;
        CGSize nat = track.naturalSize;
        CGAffineTransform t = track.preferredTransform;
        turn = nav_quarter_turn_degrees(t);
        if (nat.width > 0 && nat.height > 0) {
            if (turn == 90 || turn == 270) {
                w = (int32_t)llround(fabs((double)nat.height));
                h = (int32_t)llround(fabs((double)nat.width));
            } else {
                w = (int32_t)llround(fabs((double)nat.width));
                h = (int32_t)llround(fabs((double)nat.height));
            }
        }
    }
    if (outW) *outW = w;
    if (outH) *outH = h;
    if (outTurnDeg) *outTurnDeg = turn;
}

static BOOL nav_wait_asset_keys(AVURLAsset *asset, NSArray<NSString *> *keys, double timeoutSeconds, NSError **outError) {
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    [asset loadValuesAsynchronouslyForKeys:keys completionHandler:^{
        dispatch_semaphore_signal(sem);
    }];
    dispatch_time_t deadline = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(timeoutSeconds * NSEC_PER_SEC));
    if (dispatch_semaphore_wait(sem, deadline) != 0) {
        [asset cancelLoading];
        return NO;
    }
    for (NSString *key in keys) {
        NSError *err = nil;
        AVKeyValueStatus st = [asset statusOfValueForKey:key error:&err];
        if (st == AVKeyValueStatusFailed) {
            if (outError) *outError = err;
            return NO;
        }
        if (st != AVKeyValueStatusLoaded) {
            return NO;
        }
    }
    return YES;
}

static uint8_t *nav_render_cgimage_bgra(
    CGImageRef cgImage,
    int32_t dstW,
    int32_t dstH,
    int32_t rotationDegrees,
    int32_t *outByteSize
) {
    if (!cgImage || dstW <= 0 || dstH <= 0) return NULL;
    size_t rawW = CGImageGetWidth(cgImage);
    size_t rawH = CGImageGetHeight(cgImage);
    if (rawW == 0 || rawH == 0) return NULL;
    size_t stride = (size_t)dstW * 4;
    size_t totalBytes = stride * (size_t)dstH;
    uint8_t *buf = (uint8_t *)calloc(1, totalBytes);
    if (!buf) return NULL;
    CGContextRef ctx = CGBitmapContextCreate(
        buf,
        (size_t)dstW,
        (size_t)dstH,
        8,
        stride,
        nav_srgb_colorspace(),
        (CGBitmapInfo)(kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst)
    );
    if (!ctx) {
        free(buf);
        return NULL;
    }
    CGContextSetInterpolationQuality(ctx, kCGInterpolationHigh);
    if (rotationDegrees == 0) {
        CGContextDrawImage(ctx, CGRectMake(0.0, 0.0, (CGFloat)dstW, (CGFloat)dstH), cgImage);
    } else {
        CGContextTranslateCTM(ctx, (CGFloat)dstW * 0.5, (CGFloat)dstH * 0.5);
        // CoreGraphics Y-up bitmap context rotates visually clockwise with a negative angle
        CGContextRotateCTM(ctx, -(CGFloat)rotationDegrees * (M_PI / 180.0));
        CGFloat sx = (rotationDegrees == 90 || rotationDegrees == 270)
            ? ((CGFloat)dstH / (CGFloat)rawW)
            : ((CGFloat)dstW / (CGFloat)rawW);
        CGFloat sy = (rotationDegrees == 90 || rotationDegrees == 270)
            ? ((CGFloat)dstW / (CGFloat)rawH)
            : ((CGFloat)dstH / (CGFloat)rawH);
        CGContextScaleCTM(ctx, sx, sy);
        CGContextDrawImage(
            ctx,
            CGRectMake(-(CGFloat)rawW * 0.5, -(CGFloat)rawH * 0.5, (CGFloat)rawW, (CGFloat)rawH),
            cgImage
        );
    }
    CGContextRelease(ctx);
    if (outByteSize) *outByteSize = (int32_t)totalBytes;
    return buf;
}

@interface NavPlayerObj : NSObject
@property (nonatomic, strong) NSLock *lock;
@property (nonatomic, strong) AVPlayer *player;
@property (nonatomic, strong) AVPlayerItem *item;
@property (nonatomic, strong) AVPlayerItemVideoOutput *videoOutput;
@property (nonatomic, strong) id endObserver;
@property (nonatomic, strong) dispatch_semaphore_t readySem;
@property (nonatomic, assign) BOOL statusObserved;
@property (nonatomic, assign) BOOL released;
@property (nonatomic, assign) BOOL ended;
@property (nonatomic, assign) BOOL desiredPlaying;
@property (nonatomic, assign) float desiredRate;
@property (nonatomic, assign) BOOL seeking;
@property (nonatomic, assign) int64_t seekTargetMs;
@property (nonatomic, assign) int64_t seekGen;
@property (nonatomic, assign) int32_t displayW;
@property (nonatomic, assign) int32_t displayH;
@property (nonatomic, assign) int32_t turnDegrees;
@property (nonatomic, assign) int32_t targetMaxW;
@property (nonatomic, assign) int32_t targetMaxH;
@property (nonatomic, assign) int64_t durationMs;
@end

static char kNavStatusContextStorage = 0;
static void * const kNavStatusContext = &kNavStatusContextStorage;
static NSMutableDictionary<NSNumber *, NavPlayerObj *> *gNavPlayers = nil;
static int64_t gNavNextHandle = 1;

static void nav_registry_init(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        gNavPlayers = [[NSMutableDictionary alloc] init];
    });
}

static int64_t nav_register_player(NavPlayerObj *obj) {
    nav_registry_init();
    @synchronized (gNavPlayers) {
        int64_t h = gNavNextHandle++;
        gNavPlayers[@(h)] = obj;
        return h;
    }
}

static NavPlayerObj *nav_borrow(int64_t handle) {
    if (handle <= 0) return nil;
    nav_registry_init();
    @synchronized (gNavPlayers) {
        return gNavPlayers[@(handle)];
    }
}

static NavPlayerObj *nav_unregister_player(int64_t handle) {
    if (handle <= 0) return nil;
    nav_registry_init();
    @synchronized (gNavPlayers) {
        NSNumber *key = @(handle);
        NavPlayerObj *obj = gNavPlayers[key];
        if (obj) [gNavPlayers removeObjectForKey:key];
        return obj;
    }
}

@implementation NavPlayerObj

- (void)observeValueForKeyPath:(NSString *)keyPath
                      ofObject:(id)object
                        change:(NSDictionary<NSKeyValueChangeKey, id> *)change
                       context:(void *)context {
    if (context == kNavStatusContext && object == self.item && [keyPath isEqualToString:@"status"]) {
        AVPlayerItemStatus st = self.item.status;
        if (st == AVPlayerItemStatusReadyToPlay || st == AVPlayerItemStatusFailed) {
            dispatch_semaphore_t sem = self.readySem;
            if (sem) dispatch_semaphore_signal(sem);
        }
        return;
    }
    [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
}

- (void)cleanup {
    [self.lock lock];
    if (self.released) {
        [self.lock unlock];
        return;
    }
    self.released = YES;
    self.desiredPlaying = NO;
    AVPlayer *p = self.player;
    AVPlayerItem *it = self.item;
    AVPlayerItemVideoOutput *vo = self.videoOutput;
    id endObs = self.endObserver;
    BOOL observed = self.statusObserved;
    self.statusObserved = NO;
    self.endObserver = nil;
    self.videoOutput = nil;
    self.item = nil;
    self.player = nil;
    [self.lock unlock];

    if (endObs) {
        [[NSNotificationCenter defaultCenter] removeObserver:endObs];
    }
    if (it && observed) {
        @try {
            [it removeObserver:self forKeyPath:@"status" context:kNavStatusContext];
        } @catch (__unused NSException *ex) {
        }
    }
    if (it && vo) {
        [it removeOutput:vo];
    }
    if (p) {
        [p pause];
        [p replaceCurrentItemWithPlayerItem:nil];
    }
}

@end

int32_t nav_available(void) {
    return 1;
}

static BOOL nav_is_recoverable_poster_error(NSError *error) {
    if (!error) return YES;
    if (![error.domain isEqualToString:AVFoundationErrorDomain]) return NO;
    return error.code == AVErrorNoImageAtTime ||
        error.code == AVErrorDecodeFailed ||
        error.code == AVErrorInvalidSourceMedia ||
        error.code == AVErrorUnknown;
}

static void nav_nearest_video_time(
    AVAssetTrack *videoTrack,
    CMTime requestedTime,
    CMTime *outSnappedTime,
    CMTimeRange *outActiveRange
) {
    CMTime snapped = requestedTime;
    CMTimeRange activeRange = kCMTimeRangeInvalid;
    if (videoTrack) {
        BOOL matchedSegment = NO;
        BOOL hasFirstAfter = NO;
        CMTime firstAfterStart = kCMTimeInvalid;
        CMTimeRange firstAfterRange = kCMTimeRangeInvalid;
        BOOL hasLastBefore = NO;
        CMTime lastBeforeTime = kCMTimeInvalid;
        CMTimeRange lastBeforeRange = kCMTimeRangeInvalid;

        for (AVAssetTrackSegment *seg in videoTrack.segments) {
            if (seg.isEmpty) continue;
            CMTimeRange targetRange = seg.timeMapping.target;
            if (!CMTIMERANGE_IS_VALID(targetRange) || !CMTIME_IS_NUMERIC(targetRange.start) || !CMTIME_IS_NUMERIC(targetRange.duration)) {
                continue;
            }
            if (CMTimeGetSeconds(targetRange.duration) <= 0.0) continue;
            if (CMTimeRangeContainsTime(targetRange, requestedTime)) {
                snapped = requestedTime;
                activeRange = targetRange;
                matchedSegment = YES;
                break;
            }
            if (CMTimeCompare(targetRange.start, requestedTime) > 0) {
                if (!hasFirstAfter || CMTimeCompare(targetRange.start, firstAfterStart) < 0) {
                    hasFirstAfter = YES;
                    firstAfterStart = targetRange.start;
                    firstAfterRange = targetRange;
                }
            } else {
                CMTime segEnd = CMTimeRangeGetEnd(targetRange);
                CMTime candidate = CMTimeSubtract(segEnd, CMTimeMakeWithSeconds(0.05, 600));
                if (CMTimeCompare(candidate, targetRange.start) < 0) {
                    candidate = targetRange.start;
                }
                if (!hasLastBefore || CMTimeCompare(candidate, lastBeforeTime) > 0) {
                    hasLastBefore = YES;
                    lastBeforeTime = candidate;
                    lastBeforeRange = targetRange;
                }
            }
        }
        if (!matchedSegment) {
            if (hasFirstAfter) {
                snapped = firstAfterStart;
                activeRange = firstAfterRange;
            } else if (hasLastBefore) {
                snapped = lastBeforeTime;
                activeRange = lastBeforeRange;
            } else {
                CMTimeRange trackRange = videoTrack.timeRange;
                if (CMTIMERANGE_IS_VALID(trackRange) && CMTIME_IS_NUMERIC(trackRange.start)) {
                    activeRange = trackRange;
                    if (CMTimeCompare(requestedTime, trackRange.start) < 0) {
                        snapped = trackRange.start;
                    }
                }
            }
        }
    }
    if (outSnappedTime) *outSnappedTime = snapped;
    if (outActiveRange) *outActiveRange = activeRange;
}

int64_t nav_poster_create_at(
    const char *urlUtf8,
    int32_t maxWidth,
    int64_t timeMs,
    int32_t *outW,
    int32_t *outH,
    int32_t *outPictureW,
    int32_t *outPictureH,
    int64_t *outDurationMs,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        NSURL *url = nav_url_from_utf8(urlUtf8);
        if (!url) {
            nav_write_err(nil, "Invalid video URL", errBuf, errBufLen);
            return 0;
        }
        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:url options:nil];
        NSError *loadErr = nil;
        double timeout = [url isFileURL] ? 10.0 : 25.0;
        if (!nav_wait_asset_keys(asset, @[@"duration", @"tracks"], timeout, &loadErr)) {
            nav_write_err(loadErr, "Timed out loading video metadata", errBuf, errBufLen);
            return 0;
        }
        int32_t dispW = 0;
        int32_t dispH = 0;
        int32_t turn = 0;
        nav_display_dimensions(asset, &dispW, &dispH, &turn);
        if (dispW <= 0 || dispH <= 0) {
            nav_write_err(nil, "No video track found", errBuf, errBufLen);
            return 0;
        }
        CMTime dur = asset.duration;
        int64_t durMs = CMTIME_IS_NUMERIC(dur) ? (int64_t)llround(CMTimeGetSeconds(dur) * 1000.0) : 0;
        if (durMs < 0) durMs = 0;

        int64_t targetMs = timeMs < 0 ? 0 : timeMs;
        if (durMs > 0 && targetMs > durMs) targetMs = durMs;
        if (durMs > 100 && targetMs >= durMs) targetMs = durMs - 50;

        AVAssetTrack *videoTrack = [asset tracksWithMediaType:AVMediaTypeVideo].firstObject;
        CMTime requestedTime = targetMs > 0 ? CMTimeMakeWithSeconds((double)targetMs / 1000.0, 600) : kCMTimeZero;
        CMTime snappedTime = requestedTime;
        CMTimeRange activeRange = kCMTimeRangeInvalid;
        nav_nearest_video_time(videoTrack, requestedTime, &snappedTime, &activeRange);

        AVAssetImageGenerator *gen = [AVAssetImageGenerator assetImageGeneratorWithAsset:asset];
        gen.appliesPreferredTrackTransform = YES;
        if (maxWidth > 0 && dispW > maxWidth) {
            int32_t targetH = (int32_t)llround((double)dispH * ((double)maxWidth / (double)dispW));
            if (targetH < 1) targetH = 1;
            gen.maximumSize = CGSizeMake((CGFloat)maxWidth, (CGFloat)targetH);
        }
        NSError *imgErr = nil;
        CGImageRef cgImg = NULL;
        if (targetMs > 0) {
            gen.requestedTimeToleranceBefore = kCMTimeZero;
            gen.requestedTimeToleranceAfter = kCMTimeZero;
            cgImg = [gen copyCGImageAtTime:snappedTime actualTime:NULL error:&imgErr];
            if (!cgImg && nav_is_recoverable_poster_error(imgErr)) {
                imgErr = nil;
                gen.requestedTimeToleranceBefore = CMTimeMakeWithSeconds(1.0, 600);
                gen.requestedTimeToleranceAfter = CMTimeMakeWithSeconds(2.0, 600);
                cgImg = [gen copyCGImageAtTime:snappedTime actualTime:NULL error:&imgErr];
            }
        } else {
            gen.requestedTimeToleranceBefore = CMTimeMakeWithSeconds(1.0, 600);
            gen.requestedTimeToleranceAfter = CMTimeMakeWithSeconds(2.0, 600);
            cgImg = [gen copyCGImageAtTime:snappedTime actualTime:NULL error:&imgErr];
        }
        if (!cgImg && nav_is_recoverable_poster_error(imgErr)) {
            imgErr = nil;
            gen.requestedTimeToleranceBefore = kCMTimePositiveInfinity;
            gen.requestedTimeToleranceAfter = kCMTimePositiveInfinity;
            cgImg = [gen copyCGImageAtTime:snappedTime actualTime:NULL error:&imgErr];
        }
        if (!cgImg && nav_is_recoverable_poster_error(imgErr)) {
            double rangeStartSec = 0.0;
            double rangeDurSec = (double)durMs / 1000.0;
            if (CMTIMERANGE_IS_VALID(activeRange) && CMTIME_IS_NUMERIC(activeRange.start) && CMTIME_IS_NUMERIC(activeRange.duration)) {
                double s = CMTimeGetSeconds(activeRange.start);
                double d = CMTimeGetSeconds(activeRange.duration);
                if (isfinite(s) && isfinite(d) && d > 0.0) {
                    rangeStartSec = s;
                    rangeDurSec = d;
                }
            }
            if (rangeDurSec > 0.05) {
                double snappedSec = CMTIME_IS_NUMERIC(snappedTime) ? CMTimeGetSeconds(snappedTime) : 0.0;
                double probes[2] = {
                    rangeStartSec + fmin(0.5, rangeDurSec * 0.25),
                    rangeStartSec + rangeDurSec * 0.5,
                };
                gen.requestedTimeToleranceBefore = kCMTimePositiveInfinity;
                gen.requestedTimeToleranceAfter = kCMTimePositiveInfinity;
                for (int i = 0; i < 2 && !cgImg && nav_is_recoverable_poster_error(imgErr); i++) {
                    if (fabs(probes[i] - snappedSec) < 0.02) continue;
                    if (i > 0 && fabs(probes[i] - probes[i - 1]) < 0.02) continue;
                    imgErr = nil;
                    CMTime probeTime = CMTimeMakeWithSeconds(probes[i], 600);
                    cgImg = [gen copyCGImageAtTime:probeTime actualTime:NULL error:&imgErr];
                }
            }
        }
        if (!cgImg) {
            nav_write_err(imgErr, "Could not decode frame", errBuf, errBufLen);
            return 0;
        }
        int32_t picW = (int32_t)CGImageGetWidth(cgImg);
        int32_t picH = (int32_t)CGImageGetHeight(cgImg);
        int32_t byteSize = 0;
        // AVAssetImageGenerator already applied preferredTransform (rotationDegrees = 0)
        uint8_t *bytes = nav_render_cgimage_bgra(cgImg, picW, picH, 0, &byteSize);
        CGImageRelease(cgImg);
        if (!bytes || byteSize <= 0) {
            if (bytes) free(bytes);
            nav_write_err(nil, "Could not convert poster frame to BGRA", errBuf, errBufLen);
            return 0;
        }
        NavPosterBuffer *poster = (NavPosterBuffer *)calloc(1, sizeof(NavPosterBuffer));
        if (!poster) {
            free(bytes);
            return 0;
        }
        poster->bytes = bytes;
        poster->byteSize = byteSize;
        if (outW) *outW = dispW;
        if (outH) *outH = dispH;
        if (outPictureW) *outPictureW = picW;
        if (outPictureH) *outPictureH = picH;
        if (outDurationMs) *outDurationMs = durMs;
        return (int64_t)(intptr_t)poster;
    }
}

int64_t nav_poster_create(
    const char *urlUtf8,
    int32_t maxWidth,
    int32_t *outW,
    int32_t *outH,
    int32_t *outPictureW,
    int32_t *outPictureH,
    int64_t *outDurationMs,
    char *errBuf,
    int32_t errBufLen
) {
    return nav_poster_create_at(urlUtf8, maxWidth, 0, outW, outH, outPictureW, outPictureH, outDurationMs, errBuf, errBufLen);
}

int32_t nav_poster_copy_and_free(int64_t posterHandle, uint8_t *dstBgra, int32_t dstCap) {
    if (posterHandle == 0) return -1;
    NavPosterBuffer *poster = (NavPosterBuffer *)(intptr_t)posterHandle;
    int32_t size = poster->byteSize;
    if (dstBgra && poster->bytes && size > 0 && dstCap >= size) {
        memcpy(dstBgra, poster->bytes, (size_t)size);
    }
    if (poster->bytes) free(poster->bytes);
    free(poster);
    return size;
}

int64_t nav_open(
    const char *urlUtf8,
    int32_t maxWidth,
    int32_t *outDisplayW,
    int32_t *outDisplayH,
    int64_t *outDurationMs,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        NSURL *url = nav_url_from_utf8(urlUtf8);
        if (!url) {
            nav_write_err(nil, "Invalid video URL", errBuf, errBufLen);
            return 0;
        }
        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:url options:nil];
        NSError *loadErr = nil;
        double timeout = [url isFileURL] ? 10.0 : 25.0;
        if (!nav_wait_asset_keys(asset, @[@"playable", @"duration", @"tracks"], timeout, &loadErr)) {
            nav_write_err(loadErr, "Timed out opening video asset", errBuf, errBufLen);
            return 0;
        }
        int32_t dispW = 0;
        int32_t dispH = 0;
        int32_t turn = 0;
        nav_display_dimensions(asset, &dispW, &dispH, &turn);
        if (dispW <= 0 || dispH <= 0) {
            nav_write_err(nil, "Video has no readable video track", errBuf, errBufLen);
            return 0;
        }

        NSDictionary *pbAttrs = @{
            (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA),
        };
        AVPlayerItemVideoOutput *vo = [[AVPlayerItemVideoOutput alloc] initWithPixelBufferAttributes:pbAttrs];
        vo.suppressesPlayerRendering = YES;

        AVPlayerItem *item = [AVPlayerItem playerItemWithAsset:asset];
        if (@available(macOS 10.12, *)) {
            item.preferredForwardBufferDuration = [url isFileURL] ? 2.0 : 8.0;
        }
        [item addOutput:vo];

        NavPlayerObj *obj = [[NavPlayerObj alloc] init];
        obj.lock = [[NSLock alloc] init];
        obj.item = item;
        obj.videoOutput = vo;
        obj.displayW = dispW;
        obj.displayH = dispH;
        obj.turnDegrees = turn;
        obj.targetMaxW = maxWidth > 0 ? maxWidth : dispW;
        obj.targetMaxH = 0;
        obj.readySem = dispatch_semaphore_create(0);

        [item addObserver:obj forKeyPath:@"status" options:NSKeyValueObservingOptionInitial | NSKeyValueObservingOptionNew context:kNavStatusContext];
        obj.statusObserved = YES;

        AVPlayer *player = [AVPlayer playerWithPlayerItem:item];
        if (@available(macOS 10.12, *)) {
            player.automaticallyWaitsToMinimizeStalling = YES;
        }
        obj.player = player;

        __weak NavPlayerObj *weakObj = obj;
        obj.endObserver = [[NSNotificationCenter defaultCenter]
            addObserverForName:AVPlayerItemDidPlayToEndTimeNotification
                        object:item
                         queue:nil
                    usingBlock:^(__unused NSNotification *note) {
            NavPlayerObj *strong = weakObj;
            if (!strong) return;
            [strong.lock lock];
            if (!strong.released && !strong.seeking) {
                strong.ended = YES;
                strong.desiredPlaying = NO;
            }
            [strong.lock unlock];
        }];

        if (item.status == AVPlayerItemStatusUnknown) {
            dispatch_time_t deadline = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(timeout * NSEC_PER_SEC));
            dispatch_semaphore_wait(obj.readySem, deadline);
        }
        if (item.status != AVPlayerItemStatusReadyToPlay) {
            nav_write_err(item.error, "AVPlayerItem did not become ready", errBuf, errBufLen);
            [obj cleanup];
            return 0;
        }

        CMTime dur = item.duration;
        if (!CMTIME_IS_NUMERIC(dur)) dur = asset.duration;
        int64_t durMs = CMTIME_IS_NUMERIC(dur) ? (int64_t)llround(CMTimeGetSeconds(dur) * 1000.0) : 0;
        if (durMs < 0) durMs = 0;
        obj.durationMs = durMs;

        CGSize pres = item.presentationSize;
        if (pres.width > 0 && pres.height > 0 && (dispW <= 0 || dispH <= 0)) {
            obj.displayW = (int32_t)llround(pres.width);
            obj.displayH = (int32_t)llround(pres.height);
        }

        if (outDisplayW) *outDisplayW = obj.displayW;
        if (outDisplayH) *outDisplayH = obj.displayH;
        if (outDurationMs) *outDurationMs = obj.durationMs;
        return nav_register_player(obj);
    }
}

void nav_play(int64_t handle) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        [obj.lock lock];
        if (obj.released || !obj.player) {
            [obj.lock unlock];
            return;
        }
        BOOL wasEnded = obj.ended;
        BOOL alreadySeeking = obj.seeking;
        obj.ended = NO;
        obj.desiredPlaying = YES;
        AVPlayer *p = obj.player;
        int64_t gen = 0;
        float rate = obj.desiredRate > 0.01f ? obj.desiredRate : 1.0f;
        if (wasEnded) {
            obj.seeking = YES;
            obj.seekTargetMs = 0;
            obj.seekGen += 1;
            gen = obj.seekGen;
        }
        [obj.lock unlock];

        if (wasEnded) {
            __weak NavPlayerObj *weakObj = obj;
            [p seekToTime:kCMTimeZero
          toleranceBefore:kCMTimeZero
           toleranceAfter:kCMTimeZero
        completionHandler:^(BOOL finished) {
                NavPlayerObj *strong = weakObj;
                if (!strong) return;
                [strong.lock lock];
                BOOL shouldStart = NO;
                AVPlayer *player = nil;
                float r = 1.0f;
                if (!strong.released && strong.seekGen == gen) {
                    strong.seeking = NO;
                    if (strong.desiredPlaying) {
                        shouldStart = YES;
                        player = strong.player;
                        r = strong.desiredRate > 0.01f ? strong.desiredRate : 1.0f;
                    }
                }
                [strong.lock unlock];
                if (shouldStart && player) {
                    player.rate = r;
                }
            }];
        } else if (!alreadySeeking) {
            p.rate = rate;
        }
    }
}

void nav_set_rate(int64_t handle, float rate) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        float clamped = rate;
        if (!isfinite(clamped) || clamped < 0.25f) clamped = 0.25f;
        if (clamped > 4.0f) clamped = 4.0f;
        [obj.lock lock];
        obj.desiredRate = clamped;
        BOOL shouldApply = (!obj.released && obj.desiredPlaying && !obj.seeking);
        AVPlayer *p = shouldApply ? obj.player : nil;
        [obj.lock unlock];
        if (p) {
            p.rate = clamped;
        }
    }
}

void nav_pause(int64_t handle) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        [obj.lock lock];
        obj.desiredPlaying = NO;
        AVPlayer *p = obj.released ? nil : obj.player;
        [obj.lock unlock];
        if (p) [p pause];
    }
}

void nav_seek(int64_t handle, int64_t positionMs) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        [obj.lock lock];
        if (obj.released || !obj.player) {
            [obj.lock unlock];
            return;
        }
        int64_t dur = obj.durationMs;
        int64_t clamped = positionMs < 0 ? 0 : (dur > 0 && positionMs > dur ? dur : positionMs);
        if (clamped == 0 || (dur > 0 && clamped < dur)) {
            obj.ended = NO;
        }
        obj.seeking = YES;
        obj.seekTargetMs = clamped;
        obj.seekGen += 1;
        int64_t gen = obj.seekGen;
        AVPlayer *p = obj.player;
        [obj.lock unlock];

        CMTime target = clamped == 0 ? kCMTimeZero : CMTimeMakeWithSeconds((double)clamped / 1000.0, 600);
        CMTime tol = clamped == 0 ? kCMTimeZero : CMTimeMakeWithSeconds(0.05, 600);
        __weak NavPlayerObj *weakObj = obj;
        [p seekToTime:target
      toleranceBefore:tol
       toleranceAfter:tol
    completionHandler:^(BOOL finished) {
            NavPlayerObj *strong = weakObj;
            if (!strong) return;
            [strong.lock lock];
            BOOL shouldStart = NO;
            AVPlayer *player = nil;
            float r = 1.0f;
            if (!strong.released && strong.seekGen == gen) {
                strong.seeking = NO;
                if (finished && strong.desiredPlaying) {
                    shouldStart = YES;
                    player = strong.player;
                    r = strong.desiredRate > 0.01f ? strong.desiredRate : 1.0f;
                }
            }
            [strong.lock unlock];
            if (shouldStart && player) {
                player.rate = r;
            }
        }];
    }
}

void nav_set_volume(int64_t handle, float volume) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        [obj.lock lock];
        AVPlayer *p = obj.released ? nil : obj.player;
        [obj.lock unlock];
        if (p) {
            float v = volume < 0.0f ? 0.0f : (volume > 1.0f ? 1.0f : volume);
            p.volume = v;
        }
    }
}

void nav_set_muted(int64_t handle, int32_t muted) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return;
        [obj.lock lock];
        AVPlayer *p = obj.released ? nil : obj.player;
        [obj.lock unlock];
        if (p) {
            p.muted = (muted != 0);
        }
    }
}

void nav_set_target_size(int64_t handle, int32_t maxWidth, int32_t maxHeight) {
    NavPlayerObj *obj = nav_borrow(handle);
    if (!obj) return;
    [obj.lock lock];
    if (!obj.released) {
        obj.targetMaxW = maxWidth;
        obj.targetMaxH = maxHeight;
    }
    [obj.lock unlock];
}

int32_t nav_get_state(
    int64_t handle,
    int64_t *outPositionMs,
    int64_t *outDurationMs,
    int32_t *outIsPlaying,
    int32_t *outEnded
) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return -1;
        [obj.lock lock];
        if (obj.released || !obj.player || !obj.item) {
            [obj.lock unlock];
            return -1;
        }
        AVPlayer *p = obj.player;
        AVPlayerItem *it = obj.item;
        BOOL isEnded = obj.ended;
        BOOL isSeeking = obj.seeking;
        int64_t targetMs = obj.seekTargetMs;
        BOOL failed = (it.status == AVPlayerItemStatusFailed);
        BOOL playing = !isEnded && !failed && (obj.desiredPlaying || p.rate > 0.0f);
        int64_t dur = obj.durationMs;
        if (dur <= 0) {
            CMTime itemDur = it.duration;
            if (CMTIME_IS_NUMERIC(itemDur)) {
                int64_t parsedDur = (int64_t)llround(CMTimeGetSeconds(itemDur) * 1000.0);
                if (parsedDur > 0) {
                    dur = parsedDur;
                    obj.durationMs = parsedDur;
                }
            }
        }
        [obj.lock unlock];

        int64_t posMs = targetMs;
        if (!isSeeking) {
            CMTime cur = it.currentTime;
            posMs = CMTIME_IS_NUMERIC(cur) ? (int64_t)llround(CMTimeGetSeconds(cur) * 1000.0) : 0;
        }
        if (posMs < 0) posMs = 0;
        if (dur > 0 && posMs > dur) posMs = dur;

        if (outPositionMs) *outPositionMs = isEnded && dur > 0 ? dur : posMs;
        if (outDurationMs) *outDurationMs = dur;
        if (outIsPlaying) *outIsPlaying = playing ? 1 : 0;
        if (outEnded) *outEnded = isEnded ? 1 : 0;
        return 0;
    }
}

static void nav_compute_target_size(
    int32_t dispW,
    int32_t dispH,
    int32_t reqW,
    int32_t reqH,
    int32_t *outDstW,
    int32_t *outDstH
) {
    if (dispW <= 0 || dispH <= 0) {
        *outDstW = 0;
        *outDstH = 0;
        return;
    }
    int32_t maxW = dispW > 1920 ? 1920 : dispW;
    int32_t wLimit = (reqW > 0 && reqW < maxW) ? reqW : maxW;
    if (reqH > 0) {
        int32_t wFromH = (int32_t)llround((double)reqH * (double)dispW / (double)dispH);
        if (wFromH < wLimit) wLimit = wFromH;
    }
    if (wLimit < 1) wLimit = 1;
    int32_t dstH = (int32_t)llround((double)wLimit * (double)dispH / (double)dispW);
    if (dstH < 1) dstH = 1;
    *outDstW = wLimit;
    *outDstH = dstH;
}

int32_t nav_copy_frame(
    int64_t handle,
    int32_t forceCopy,
    uint8_t *outBgra,
    int32_t outCap,
    int32_t *outW,
    int32_t *outH
) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_borrow(handle);
        if (!obj) return -1;
        [obj.lock lock];
        if (obj.released || !obj.videoOutput || !obj.item) {
            [obj.lock unlock];
            return -1;
        }
        AVPlayerItemVideoOutput *vo = obj.videoOutput;
        int32_t dispW = obj.displayW;
        int32_t dispH = obj.displayH;
        int32_t turn = obj.turnDegrees;
        int32_t reqW = obj.targetMaxW;
        int32_t reqH = obj.targetMaxH;
        [obj.lock unlock];

        CMTime itemTime = [vo itemTimeForHostTime:CACurrentMediaTime()];
        BOOL hasNew = CMTIME_IS_NUMERIC(itemTime) && [vo hasNewPixelBufferForItemTime:itemTime];
        if (!hasNew && !forceCopy) {
            return 0;
        }
        if (!CMTIME_IS_NUMERIC(itemTime)) {
            itemTime = obj.item.currentTime;
        }
        CVPixelBufferRef pb = [vo copyPixelBufferForItemTime:itemTime itemTimeForDisplay:NULL];
        if (!pb && forceCopy) {
            pb = [vo copyPixelBufferForItemTime:obj.item.currentTime itemTimeForDisplay:NULL];
        }
        if (!pb) return 0;

        int32_t dstW = 0;
        int32_t dstH = 0;
        nav_compute_target_size(dispW, dispH, reqW, reqH, &dstW, &dstH);
        if (dstW <= 0 || dstH <= 0) {
            CVPixelBufferRelease(pb);
            return -1;
        }
        int32_t needed = dstW * dstH * 4;
        if (outW) *outW = dstW;
        if (outH) *outH = dstH;
        if (!outBgra || outCap < needed) {
            CVPixelBufferRelease(pb);
            return -2;
        }

        CVPixelBufferLockBaseAddress(pb, kCVPixelBufferLock_ReadOnly);
        size_t rawW = CVPixelBufferGetWidth(pb);
        size_t rawH = CVPixelBufferGetHeight(pb);
        size_t rowBytes = CVPixelBufferGetBytesPerRow(pb);
        void *base = CVPixelBufferGetBaseAddress(pb);
        BOOL ok = NO;
        if (base && rawW > 0 && rawH > 0) {
            CGDataProviderRef provider = CGDataProviderCreateWithData(NULL, base, rowBytes * rawH, NULL);
            if (provider) {
                CGColorSpaceRef cs = nav_srgb_colorspace();
                CGImageRef cgImg = CGImageCreate(
                    rawW,
                    rawH,
                    8,
                    32,
                    rowBytes,
                    cs,
                    (CGBitmapInfo)(kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst),
                    provider,
                    NULL,
                    false,
                    kCGRenderingIntentDefault
                );
                if (cgImg) {
                    CGContextRef ctx = CGBitmapContextCreate(
                        outBgra,
                        (size_t)dstW,
                        (size_t)dstH,
                        8,
                        (size_t)dstW * 4,
                        cs,
                        (CGBitmapInfo)(kCGBitmapByteOrder32Little | kCGImageAlphaPremultipliedFirst)
                    );
                    if (ctx) {
                        CGContextSetInterpolationQuality(ctx, kCGInterpolationMedium);
                        if (turn == 0) {
                            CGContextDrawImage(ctx, CGRectMake(0.0, 0.0, (CGFloat)dstW, (CGFloat)dstH), cgImg);
                        } else {
                            CGContextTranslateCTM(ctx, (CGFloat)dstW * 0.5, (CGFloat)dstH * 0.5);
                            CGContextRotateCTM(ctx, -(CGFloat)turn * (M_PI / 180.0));
                            CGFloat sx = (turn == 90 || turn == 270)
                                ? ((CGFloat)dstH / (CGFloat)rawW)
                                : ((CGFloat)dstW / (CGFloat)rawW);
                            CGFloat sy = (turn == 90 || turn == 270)
                                ? ((CGFloat)dstW / (CGFloat)rawH)
                                : ((CGFloat)dstH / (CGFloat)rawH);
                            CGContextScaleCTM(ctx, sx, sy);
                            CGContextDrawImage(
                                ctx,
                                CGRectMake(-(CGFloat)rawW * 0.5, -(CGFloat)rawH * 0.5, (CGFloat)rawW, (CGFloat)rawH),
                                cgImg
                            );
                        }
                        CGContextRelease(ctx);
                        ok = YES;
                    }
                    CGImageRelease(cgImg);
                }
                CGDataProviderRelease(provider);
            }
        }
        CVPixelBufferUnlockBaseAddress(pb, kCVPixelBufferLock_ReadOnly);
        CVPixelBufferRelease(pb);
        return ok ? 1 : -1;
    }
}

void nav_release(int64_t handle) {
    @autoreleasepool {
        NavPlayerObj *obj = nav_unregister_player(handle);
        if (obj) [obj cleanup];
    }
}

int32_t nav_export_segments(
    const char *inputPathUtf8,
    const char *outputPathUtf8,
    const int64_t *startsMs,
    const int64_t *endsMs,
    int32_t segmentCount,
    int32_t audioTrackIndex,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        if (!inputPathUtf8 || !outputPathUtf8 || !startsMs || !endsMs || segmentCount <= 0) {
            nav_write_err(nil, "Invalid export arguments", errBuf, errBufLen);
            return -1;
        }
        NSString *inStr = [NSString stringWithUTF8String:inputPathUtf8];
        NSString *outStr = [NSString stringWithUTF8String:outputPathUtf8];
        if (!inStr || inStr.length == 0 || !outStr || outStr.length == 0) {
            nav_write_err(nil, "Invalid export paths", errBuf, errBufLen);
            return -1;
        }
        NSURL *inUrl = nav_url_from_utf8(inputPathUtf8);
        if (!inUrl) {
            nav_write_err(nil, "Invalid input URL", errBuf, errBufLen);
            return -1;
        }

        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:inUrl options:nil];
        NSError *loadErr = nil;
        if (!nav_wait_asset_keys(asset, @[@"tracks", @"duration"], 15.0, &loadErr)) {
            nav_write_err(loadErr, "Failed to load media asset", errBuf, errBufLen);
            return -1;
        }

        NSArray<AVAssetTrack *> *videoTracks = [asset tracksWithMediaType:AVMediaTypeVideo];
        NSArray<AVAssetTrack *> *audioTracks = [asset tracksWithMediaType:AVMediaTypeAudio];
        AVAssetTrack *srcVideo = videoTracks.firstObject;
        AVAssetTrack *srcAudio = nil;
        if (audioTracks.count > 0 && audioTrackIndex != -1) {
            int32_t idx = audioTrackIndex < 0 ? 0 : audioTrackIndex;
            if (idx >= (int32_t)audioTracks.count) idx = (int32_t)audioTracks.count - 1;
            srcAudio = audioTracks[(NSUInteger)idx];
        }
        if (!srcVideo && !srcAudio) {
            nav_write_err(nil, "No video or audio tracks found", errBuf, errBufLen);
            return -1;
        }

        CMTime assetDur = asset.duration;
        int64_t assetDurMs = CMTIME_IS_NUMERIC(assetDur) ? (int64_t)llround(CMTimeGetSeconds(assetDur) * 1000.0) : 0;
        if (assetDurMs <= 0) {
            nav_write_err(nil, "Asset duration is zero", errBuf, errBufLen);
            return -1;
        }

        AVMutableComposition *composition = [AVMutableComposition composition];
        AVMutableCompositionTrack *compVideo = nil;
        if (srcVideo) {
            compVideo = [composition addMutableTrackWithMediaType:AVMediaTypeVideo preferredTrackID:kCMPersistentTrackID_Invalid];
            compVideo.preferredTransform = srcVideo.preferredTransform;
        }
        AVMutableCompositionTrack *compAudio = nil;
        if (srcAudio) {
            compAudio = [composition addMutableTrackWithMediaType:AVMediaTypeAudio preferredTrackID:kCMPersistentTrackID_Invalid];
        }

        CMTime cursor = kCMTimeZero;
        BOOL insertedAny = NO;
        for (int32_t i = 0; i < segmentCount; i++) {
            int64_t sMs = startsMs[i];
            int64_t eMs = endsMs[i];
            if (sMs < 0) sMs = 0;
            if (eMs > assetDurMs) eMs = assetDurMs;
            if (eMs <= sMs) continue;

            CMTime start = CMTimeMake(sMs, 1000);
            CMTime dur = CMTimeMake(eMs - sMs, 1000);
            CMTimeRange range = CMTimeRangeMake(start, dur);

            if (compVideo && srcVideo) {
                NSError *vErr = nil;
                if (![compVideo insertTimeRange:range ofTrack:srcVideo atTime:cursor error:&vErr]) {
                    nav_write_err(vErr, "Failed to insert video segment", errBuf, errBufLen);
                    return -1;
                }
            }
            if (compAudio && srcAudio) {
                CMTime audioEnd = CMTimeRangeGetEnd(srcAudio.timeRange);
                if (CMTimeCompare(start, audioEnd) < 0) {
                    CMTime segEnd = CMTimeAdd(start, dur);
                    CMTime clampedAudioEnd = CMTimeMinimum(segEnd, audioEnd);
                    if (CMTimeCompare(clampedAudioEnd, start) > 0) {
                        CMTimeRange audioRange = CMTimeRangeMake(start, CMTimeSubtract(clampedAudioEnd, start));
                        NSError *aErr = nil;
                        [compAudio insertTimeRange:audioRange ofTrack:srcAudio atTime:cursor error:&aErr];
                    }
                }
            }
            cursor = CMTimeAdd(cursor, dur);
            insertedAny = YES;
        }

        if (!insertedAny) {
            nav_write_err(nil, "No valid segments to export", errBuf, errBufLen);
            return -1;
        }

        NSFileManager *fm = [NSFileManager defaultManager];
        [fm createDirectoryAtPath:[outStr stringByDeletingLastPathComponent]
      withIntermediateDirectories:YES
                       attributes:nil
                            error:nil];

        NSError *lastErr = nil;
        BOOL isWholeVideo = (segmentCount == 1 && startsMs[0] <= 50 && endsMs[0] >= assetDurMs - 250);
        NSArray<NSString *> *presets = isWholeVideo
            ? @[AVAssetExportPresetPassthrough, AVAssetExportPresetHighestQuality]
            : @[AVAssetExportPresetHighestQuality, AVAssetExportPresetPassthrough];
        for (NSString *preset in presets) {
            if ([fm fileExistsAtPath:outStr]) {
                [fm removeItemAtPath:outStr error:nil];
            }
            AVAssetExportSession *exporter = [AVAssetExportSession exportSessionWithAsset:composition
                                                                               presetName:preset];
            if (!exporter || ![exporter.supportedFileTypes containsObject:AVFileTypeMPEG4]) {
                continue;
            }
            exporter.outputURL = [NSURL fileURLWithPath:outStr];
            exporter.outputFileType = AVFileTypeMPEG4;
            exporter.shouldOptimizeForNetworkUse = YES;

            dispatch_semaphore_t sem = dispatch_semaphore_create(0);
            [exporter exportAsynchronouslyWithCompletionHandler:^{
                dispatch_semaphore_signal(sem);
            }];
            dispatch_time_t timeout = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(300.0 * NSEC_PER_SEC));
            if (dispatch_semaphore_wait(sem, timeout) != 0) {
                [exporter cancelExport];
                [fm removeItemAtPath:outStr error:nil];
                nav_write_err(nil, "Video export timed out", errBuf, errBufLen);
                return -1;
            }
            if (exporter.status == AVAssetExportSessionStatusCompleted) {
                NSDictionary *attrs = [fm attributesOfItemAtPath:outStr error:nil];
                if ([attrs fileSize] > 0) {
                    return 0;
                }
            }
            lastErr = exporter.error;
            [fm removeItemAtPath:outStr error:nil];
        }
        nav_write_err(lastErr, "Video export failed", errBuf, errBufLen);
        return -1;
    }
}

typedef struct {
    int32_t type; // 0=ZOOM, 1=SPOTLIGHT, 2=BLUR, 4=TEXT
    int64_t startMs;
    int64_t endMs;
    float intensity;
    float focusX;
    float focusY;
    float regionW;
    float regionH;
    int64_t transitionMs;
    int32_t textOffset;
    int32_t textLength;
    int32_t textColorArgb;
    int32_t textBg;
} NavVideoEffect;

static CIImage *nav_render_text_effect_ci(
    NSString *text,
    float intensity,
    float focusX,
    float focusY,
    int32_t colorArgb,
    BOOL withBg,
    CGRect extent
) {
    if (!text || text.length == 0) return nil;
    CGFloat ox = extent.origin.x;
    CGFloat oy = extent.origin.y;
    CGFloat W = extent.size.width;
    CGFloat H = extent.size.height;
    if (W <= 1.0 || H <= 1.0) return nil;

    double scale = fmax(0.5, fmin(2.0, (double)intensity));
    CGFloat fontSize = (CGFloat)fmax(12.0, (double)H * 0.052 * scale);
    CGFloat hPad = fontSize * 0.52;
    CGFloat vPad = fontSize * 0.24;
    CGFloat cornerRadius = fontSize * 0.32;
    CGFloat margin = (CGFloat)fmax(4.0, (double)H * 0.03);
    CGFloat maxTextW = (CGFloat)fmax(40.0, (double)W - 2.0 * (double)(margin + hPad));

    CGFloat a = ((colorArgb >> 24) & 0xFF) / 255.0;
    if (a <= 0.01) a = 1.0;
    CGFloat r = ((colorArgb >> 16) & 0xFF) / 255.0;
    CGFloat g = ((colorArgb >> 8) & 0xFF) / 255.0;
    CGFloat b = (colorArgb & 0xFF) / 255.0;
    double lum = 0.299 * (double)r + 0.587 * (double)g + 0.114 * (double)b;
    BOOL isDark = lum < 0.35;

    CTFontRef baseFont = CTFontCreateUIFontForLanguage(kCTFontUIFontSystem, fontSize, NULL);
    if (!baseFont) {
        baseFont = CTFontCreateWithName(CFSTR("HelveticaNeue-Bold"), fontSize, NULL);
    }
    if (!baseFont) return nil;
    CTFontRef boldFont = CTFontCreateCopyWithSymbolicTraits(baseFont, fontSize, NULL, kCTFontBoldTrait, kCTFontBoldTrait);
    CTFontRef useFont = boldFont ? boldFont : (CTFontRef)CFRetain(baseFont);
    CFRelease(baseFont);

    CTTextAlignment align = kCTTextAlignmentCenter;
    CTParagraphStyleSetting setting = {
        kCTParagraphStyleSpecifierAlignment,
        sizeof(CTTextAlignment),
        &align
    };
    CTParagraphStyleRef pStyle = CTParagraphStyleCreate(&setting, 1);

    CGFloat fgComps[4] = { r, g, b, a };
    CGColorRef fgColor = CGColorCreate(nav_srgb_colorspace(), fgComps);
    CFStringRef keys[] = { kCTFontAttributeName, kCTForegroundColorAttributeName, kCTParagraphStyleAttributeName };
    CFTypeRef values[] = { useFont, fgColor, pStyle };
    CFDictionaryRef attrs = CFDictionaryCreate(
        kCFAllocatorDefault,
        (const void **)keys,
        (const void **)values,
        3,
        &kCFTypeDictionaryKeyCallBacks,
        &kCFTypeDictionaryValueCallBacks
    );

    CFAttributedStringRef attrStr = CFAttributedStringCreate(kCFAllocatorDefault, (__bridge CFStringRef)text, attrs);
    CTFramesetterRef framesetter = CTFramesetterCreateWithAttributedString(attrStr);

    CGSize constraints = CGSizeMake(maxTextW, (CGFloat)H);
    CFRange fitRange = CFRangeMake(0, 0);
    CGSize suggested = CTFramesetterSuggestFrameSizeWithConstraints(framesetter, CFRangeMake(0, 0), NULL, constraints, &fitRange);
    CGFloat textW = fmin(maxTextW, ceil(suggested.width)) + 2.0;
    CGFloat textH = fmin((CGFloat)H, ceil(suggested.height)) + 2.0;
    if (textW < 2.0) textW = 2.0;
    if (textH < 2.0) textH = 2.0;

    CGFloat boxW = textW + 2.0 * hPad;
    CGFloat boxH = textH + 2.0 * vPad;
    CGFloat shadowPad = withBg ? 2.0 : (CGFloat)ceil(fmax(4.0, (double)fontSize * 0.36));
    size_t bmpW = (size_t)ceil(boxW + shadowPad * 2.0);
    size_t bmpH = (size_t)ceil(boxH + shadowPad * 2.0);
    if (bmpW == 0) bmpW = 1;
    if (bmpH == 0) bmpH = 1;

    CGContextRef ctx = CGBitmapContextCreate(
        NULL,
        bmpW,
        bmpH,
        8,
        bmpW * 4,
        nav_srgb_colorspace(),
        (CGBitmapInfo)kCGImageAlphaPremultipliedLast
    );

    CIImage *result = nil;
    if (ctx) {
        CGContextClearRect(ctx, CGRectMake(0, 0, (CGFloat)bmpW, (CGFloat)bmpH));
        CGContextSetAllowsAntialiasing(ctx, true);
        CGContextSetShouldAntialias(ctx, true);
        CGContextSetAllowsFontSmoothing(ctx, true);
        CGContextSetShouldSmoothFonts(ctx, true);

        if (withBg) {
            CGFloat bgComps[4] = {
                isDark ? 1.0 : 17.0 / 255.0,
                isDark ? 1.0 : 24.0 / 255.0,
                isDark ? 1.0 : 39.0 / 255.0,
                isDark ? 0.88 : 0.74
            };
            CGColorRef bgColor = CGColorCreate(nav_srgb_colorspace(), bgComps);
            CGFloat maxRad = fmin(cornerRadius, fmin(boxW, boxH) * 0.5);
            CGPathRef pillPath = CGPathCreateWithRoundedRect(
                CGRectMake(shadowPad, shadowPad, boxW, boxH),
                maxRad,
                maxRad,
                NULL
            );
            CGContextAddPath(ctx, pillPath);
            CGContextSetFillColorWithColor(ctx, bgColor);
            CGContextFillPath(ctx);
            CGPathRelease(pillPath);
            CGColorRelease(bgColor);
        }

        CGPathRef textPath = CGPathCreateWithRect(
            CGRectMake(shadowPad + hPad, shadowPad + vPad, textW, textH),
            NULL
        );
        CTFrameRef frame = CTFramesetterCreateFrame(framesetter, CFRangeMake(0, 0), textPath, NULL);
        if (!withBg) {
            CGContextSaveGState(ctx);
            CGFloat shComps[4] = {
                isDark ? 1.0 : 0.0,
                isDark ? 1.0 : 0.0,
                isDark ? 1.0 : 0.0,
                0.85
            };
            CGColorRef shColor = CGColorCreate(nav_srgb_colorspace(), shComps);
            CGContextSetShadowWithColor(
                ctx,
                CGSizeMake(0.0, -(CGFloat)fmax(1.0, (double)fontSize * 0.06)),
                (CGFloat)fmax(2.0, (double)fontSize * 0.16),
                shColor
            );
            CTFrameDraw(frame, ctx);
            CGColorRelease(shColor);
            CGContextRestoreGState(ctx);
        } else {
            CTFrameDraw(frame, ctx);
        }
        CFRelease(frame);
        CGPathRelease(textPath);

        CGImageRef cgImg = CGBitmapContextCreateImage(ctx);
        if (cgImg) {
            CIImage *base = [CIImage imageWithCGImage:cgImg];
            CGFloat maxLeft = (CGFloat)fmax((double)margin, (double)(W - boxW - margin));
            CGFloat maxTop = (CGFloat)fmax((double)margin, (double)(H - boxH - margin));
            CGFloat boxLeft = (CGFloat)fmax((double)margin, fmin((double)maxLeft, (double)(focusX * W - boxW * 0.5)));
            CGFloat boxTopDown = (CGFloat)fmax((double)margin, fmin((double)maxTop, (double)(focusY * H - boxH * 0.5)));
            CGFloat boxBottom = H - boxTopDown - boxH;
            CGAffineTransform translate = CGAffineTransformMakeTranslation(ox + boxLeft - shadowPad, oy + boxBottom - shadowPad);
            result = [base imageByApplyingTransform:translate];
            CGImageRelease(cgImg);
        }
        CGContextRelease(ctx);
    }

    CFRelease(framesetter);
    CFRelease(attrStr);
    CFRelease(attrs);
    CGColorRelease(fgColor);
    CFRelease(pStyle);
    CFRelease(useFont);
    return result;
}

static double nav_effect_progress(const NavVideoEffect *eff, double posMs) {
    if (!eff || posMs < (double)eff->startMs || posMs > (double)eff->endMs) return 0.0;
    double dur = (double)(eff->endMs - eff->startMs);
    if (dur <= 0.0) return 0.0;
    if (eff->transitionMs <= 0) return 1.0;
    double tr = fmin((double)eff->transitionMs, dur * 0.5);
    if (tr < 1.0) tr = 1.0;
    double raw = 1.0;
    if (posMs < (double)eff->startMs + tr) {
        raw = (posMs - (double)eff->startMs) / tr;
    } else if (posMs > (double)eff->endMs - tr) {
        raw = ((double)eff->endMs - posMs) / tr;
    }
    if (raw < 0.0) raw = 0.0;
    if (raw > 1.0) raw = 1.0;
    return raw * raw * (3.0 - 2.0 * raw);
}

int32_t nav_export_with_effects(
    const char *inputPathUtf8,
    const char *outputPathUtf8,
    const int64_t *clipStartsMs,
    const int64_t *clipEndsMs,
    const float *clipSpeeds,
    int32_t clipCount,
    const int32_t *effTypes,
    const int64_t *effStartsMs,
    const int64_t *effEndsMs,
    const float *effIntensities,
    const float *effFocusX,
    const float *effFocusY,
    const float *effRegionW,
    const float *effRegionH,
    const int64_t *effTransitionMs,
    int32_t effectCount,
    const uint8_t *effTextsUtf8,
    int32_t effTextsUtf8Len,
    const int32_t *effTextOffsets,
    const int32_t *effTextLengths,
    const int32_t *effTextColors,
    const int32_t *effTextBgs,
    int32_t audioTrackIndex,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        if (!inputPathUtf8 || !outputPathUtf8 || !clipStartsMs || !clipEndsMs || !clipSpeeds || clipCount <= 0) {
            nav_write_err(nil, "Invalid effects export arguments", errBuf, errBufLen);
            return -1;
        }
        NSString *outStr = [NSString stringWithUTF8String:outputPathUtf8];
        NSURL *inUrl = nav_url_from_utf8(inputPathUtf8);
        if (!outStr || outStr.length == 0 || !inUrl) {
            nav_write_err(nil, "Invalid export paths", errBuf, errBufLen);
            return -1;
        }

        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:inUrl options:nil];
        NSError *loadErr = nil;
        if (!nav_wait_asset_keys(asset, @[@"tracks", @"duration"], 15.0, &loadErr)) {
            nav_write_err(loadErr, "Failed to load media asset", errBuf, errBufLen);
            return -1;
        }

        AVAssetTrack *srcVideo = [asset tracksWithMediaType:AVMediaTypeVideo].firstObject;
        NSArray<AVAssetTrack *> *audioTracks = [asset tracksWithMediaType:AVMediaTypeAudio];
        AVAssetTrack *srcAudio = nil;
        if (audioTracks.count > 0 && audioTrackIndex != -1) {
            int32_t idx = audioTrackIndex < 0 ? 0 : audioTrackIndex;
            if (idx >= (int32_t)audioTracks.count) idx = (int32_t)audioTracks.count - 1;
            srcAudio = audioTracks[(NSUInteger)idx];
        }
        if (!srcVideo) {
            nav_write_err(nil, "No video track found", errBuf, errBufLen);
            return -1;
        }

        CMTime assetDur = asset.duration;
        int64_t assetDurMs = CMTIME_IS_NUMERIC(assetDur) ? (int64_t)llround(CMTimeGetSeconds(assetDur) * 1000.0) : 0;
        if (assetDurMs <= 0) {
            nav_write_err(nil, "Asset duration is zero", errBuf, errBufLen);
            return -1;
        }

        AVMutableComposition *composition = [AVMutableComposition composition];
        AVMutableCompositionTrack *compVideo = [composition addMutableTrackWithMediaType:AVMediaTypeVideo
                                                                        preferredTrackID:kCMPersistentTrackID_Invalid];
        compVideo.preferredTransform = srcVideo.preferredTransform;
        AVMutableCompositionTrack *compAudio = nil;
        if (srcAudio) {
            compAudio = [composition addMutableTrackWithMediaType:AVMediaTypeAudio
                                                 preferredTrackID:kCMPersistentTrackID_Invalid];
        }

        CMTime cursor = kCMTimeZero;
        BOOL insertedAny = NO;
        BOOL hasSpeedChange = NO;
        for (int32_t i = 0; i < clipCount; i++) {
            int64_t sMs = clipStartsMs[i];
            int64_t eMs = clipEndsMs[i];
            if (sMs < 0) sMs = 0;
            if (eMs > assetDurMs) eMs = assetDurMs;
            if (eMs <= sMs) continue;

            float speed = clipSpeeds[i];
            if (!isfinite(speed) || speed < 0.25f) speed = 0.25f;
            if (speed > 4.0f) speed = 4.0f;

            CMTime start = CMTimeMake(sMs, 1000);
            CMTime dur = CMTimeMake(eMs - sMs, 1000);
            CMTimeRange range = CMTimeRangeMake(start, dur);

            NSError *vErr = nil;
            if (![compVideo insertTimeRange:range ofTrack:srcVideo atTime:cursor error:&vErr]) {
                nav_write_err(vErr, "Failed to insert video clip", errBuf, errBufLen);
                return -1;
            }
            if (compAudio && srcAudio) {
                CMTime audioEnd = CMTimeRangeGetEnd(srcAudio.timeRange);
                if (CMTimeCompare(start, audioEnd) < 0) {
                    CMTime segEnd = CMTimeAdd(start, dur);
                    CMTime clampedAudioEnd = CMTimeMinimum(segEnd, audioEnd);
                    if (CMTimeCompare(clampedAudioEnd, start) > 0) {
                        CMTimeRange audioRange = CMTimeRangeMake(start, CMTimeSubtract(clampedAudioEnd, start));
                        NSError *aErr = nil;
                        [compAudio insertTimeRange:audioRange ofTrack:srcAudio atTime:cursor error:&aErr];
                    }
                }
            }

            if (fabsf(speed - 1.0f) > 0.01f) {
                hasSpeedChange = YES;
                int64_t scaledMs = (int64_t)llround((double)(eMs - sMs) / (double)speed);
                if (scaledMs < 1) scaledMs = 1;
                CMTime scaledDur = CMTimeMake(scaledMs, 1000);
                CMTimeRange insertedRange = CMTimeRangeMake(cursor, dur);
                [compVideo scaleTimeRange:insertedRange toDuration:scaledDur];
                if (compAudio && CMTimeCompare(cursor, compAudio.timeRange.duration) < 0) {
                    CMTime aAvail = CMTimeSubtract(CMTimeRangeGetEnd(compAudio.timeRange), cursor);
                    CMTime aRangeDur = CMTimeMinimum(dur, aAvail);
                    if (CMTimeCompare(aRangeDur, kCMTimeZero) > 0) {
                        CMTime aScaled = CMTimeMake((int64_t)llround(CMTimeGetSeconds(aRangeDur) * 1000.0 / (double)speed), 1000);
                        if (CMTimeCompare(aScaled, kCMTimeZero) > 0) {
                            [compAudio scaleTimeRange:CMTimeRangeMake(cursor, aRangeDur) toDuration:aScaled];
                        }
                    }
                }
                cursor = CMTimeAdd(cursor, scaledDur);
            } else {
                cursor = CMTimeAdd(cursor, dur);
            }
            insertedAny = YES;
        }

        if (!insertedAny) {
            nav_write_err(nil, "No valid clips to export", errBuf, errBufLen);
            return -1;
        }

        NSData *effectsData = nil;
        NSData *textsData = nil;
        int32_t validEffectCount = 0;
        if (effectCount > 0 && effTypes && effStartsMs && effEndsMs && effIntensities &&
            effFocusX && effFocusY && effRegionW && effRegionH && effTransitionMs) {
            if (effTextsUtf8 && effTextsUtf8Len > 0) {
                textsData = [NSData dataWithBytes:effTextsUtf8 length:(NSUInteger)effTextsUtf8Len];
            }
            NSMutableData *buf = [NSMutableData dataWithLength:(NSUInteger)effectCount * sizeof(NavVideoEffect)];
            NavVideoEffect *arr = (NavVideoEffect *)buf.mutableBytes;
            for (int32_t i = 0; i < effectCount; i++) {
                arr[i].type = effTypes[i];
                arr[i].startMs = effStartsMs[i];
                arr[i].endMs = effEndsMs[i];
                arr[i].intensity = effIntensities[i];
                arr[i].focusX = effFocusX[i];
                arr[i].focusY = effFocusY[i];
                arr[i].regionW = effRegionW[i];
                arr[i].regionH = effRegionH[i];
                arr[i].transitionMs = effTransitionMs[i];
                arr[i].textOffset = effTextOffsets ? effTextOffsets[i] : 0;
                arr[i].textLength = effTextLengths ? effTextLengths[i] : 0;
                arr[i].textColorArgb = effTextColors ? effTextColors[i] : (int32_t)0xFFFFFFFF;
                arr[i].textBg = effTextBgs ? effTextBgs[i] : 1;
            }
            effectsData = [buf copy];
            validEffectCount = effectCount;
        }

        NSFileManager *fm = [NSFileManager defaultManager];
        [fm createDirectoryAtPath:[outStr stringByDeletingLastPathComponent]
      withIntermediateDirectories:YES
                       attributes:nil
                            error:nil];
        if ([fm fileExistsAtPath:outStr]) {
            [fm removeItemAtPath:outStr error:nil];
        }

        AVAssetExportSession *exporter = [AVAssetExportSession exportSessionWithAsset:composition
                                                                           presetName:AVAssetExportPresetHighestQuality];
        if (!exporter || ![exporter.supportedFileTypes containsObject:AVFileTypeMPEG4]) {
            nav_write_err(nil, "Could not create AVAssetExportSession", errBuf, errBufLen);
            return -1;
        }
        exporter.outputURL = [NSURL fileURLWithPath:outStr];
        exporter.outputFileType = AVFileTypeMPEG4;
        exporter.shouldOptimizeForNetworkUse = YES;

        if (validEffectCount > 0 && effectsData) {
            NSMutableDictionary<NSNumber *, NSDictionary *> *textCache = [NSMutableDictionary dictionary];
            AVVideoComposition *videoComp = [AVVideoComposition videoCompositionWithAsset:composition
                                                             applyingCIFiltersWithHandler:^(AVAsynchronousCIImageFilteringRequest *request) {
                CIImage *img = request.sourceImage;
                CGRect extent = img.extent;
                CGFloat ox = extent.origin.x;
                CGFloat oy = extent.origin.y;
                CGFloat W = extent.size.width;
                CGFloat H = extent.size.height;
                if (W <= 1.0 || H <= 1.0) {
                    [request finishWithImage:img context:nil];
                    return;
                }
                double tMs = CMTimeGetSeconds(request.compositionTime) * 1000.0;
                const NavVideoEffect *effs = (const NavVideoEffect *)effectsData.bytes;

                // Pass 1: BLUR (type == 2)
                for (int32_t i = 0; i < validEffectCount; i++) {
                    if (effs[i].type != 2) continue;
                    double p = nav_effect_progress(&effs[i], tMs);
                    if (p <= 0.001) continue;
                    double strength = fmax(0.1, fmin(1.0, (double)effs[i].intensity));
                    double radius = (6.0 + 26.0 * strength) * p;
                    CGFloat rw = fmax(4.0, (CGFloat)effs[i].regionW * W);
                    CGFloat rh = fmax(4.0, (CGFloat)effs[i].regionH * H);
                    CGFloat cx = ox + (CGFloat)effs[i].focusX * W;
                    CGFloat cy = oy + (1.0 - (CGFloat)effs[i].focusY) * H;
                    CGRect box = CGRectIntersection(extent, CGRectMake(cx - rw * 0.5, cy - rh * 0.5, rw, rh));
                    if (CGRectIsEmpty(box)) continue;
                    CIImage *clamped = [img imageByClampingToExtent];
                    CIFilter *blur = [CIFilter filterWithName:@"CIGaussianBlur"
                                          withInputParameters:@{
                                              kCIInputImageKey: clamped,
                                              kCIInputRadiusKey: @(radius),
                                          }];
                    CIImage *blurredRegion = [blur.outputImage imageByCroppingToRect:box];
                    if (blurredRegion) {
                        img = [[blurredRegion imageByCompositingOverImage:img] imageByCroppingToRect:extent];
                    }
                }

                // Pass 2: SPOTLIGHT (type == 1)
                for (int32_t i = 0; i < validEffectCount; i++) {
                    if (effs[i].type != 1) continue;
                    double p = nav_effect_progress(&effs[i], tMs);
                    if (p <= 0.001) continue;
                    double alpha = fmax(0.05, fmin(0.92, (double)effs[i].intensity * p));
                    CGFloat rw = fmax(4.0, (CGFloat)effs[i].regionW * W);
                    CGFloat rh = fmax(4.0, (CGFloat)effs[i].regionH * H);
                    CGFloat cx = ox + (CGFloat)effs[i].focusX * W;
                    CGFloat cy = oy + (1.0 - (CGFloat)effs[i].focusY) * H;
                    CGRect box = CGRectIntersection(extent, CGRectMake(cx - rw * 0.5, cy - rh * 0.5, rw, rh));
                    if (CGRectIsEmpty(box)) continue;

                    CIImage *dimOverlay = [[CIImage imageWithColor:[CIColor colorWithRed:0 green:0 blue:0 alpha:alpha]]
                                           imageByCroppingToRect:extent];
                    CIImage *dimmed = [[dimOverlay imageByCompositingOverImage:img] imageByCroppingToRect:extent];

                    CIImage *blackBg = [[CIImage imageWithColor:[CIColor blackColor]] imageByCroppingToRect:extent];
                    CIImage *whiteBox = [[CIImage imageWithColor:[CIColor whiteColor]] imageByCroppingToRect:box];
                    CIImage *rawMask = [[whiteBox imageByCompositingOverImage:blackBg] imageByClampingToExtent];
                    double feather = fmax(6.0, fmin((double)W, (double)H) * 0.014);
                    CIFilter *maskBlur = [CIFilter filterWithName:@"CIGaussianBlur"
                                              withInputParameters:@{
                                                  kCIInputImageKey: rawMask,
                                                  kCIInputRadiusKey: @(feather),
                                              }];
                    CIImage *softMask = [maskBlur.outputImage imageByCroppingToRect:extent];
                    CIFilter *blend = [CIFilter filterWithName:@"CIBlendWithMask"
                                           withInputParameters:@{
                                               kCIInputImageKey: img,
                                               kCIInputBackgroundImageKey: dimmed,
                                               kCIInputMaskImageKey: softMask,
                                           }];
                    if (blend.outputImage) {
                        img = [blend.outputImage imageByCroppingToRect:extent];
                    }
                }

                // Pass 3: ZOOM (type == 0) — pick strongest active zoom
                double bestZ = 1.0;
                double bestFx = 0.5;
                double bestFy = 0.5;
                for (int32_t i = 0; i < validEffectCount; i++) {
                    if (effs[i].type != 0) continue;
                    double p = nav_effect_progress(&effs[i], tMs);
                    if (p <= 0.001) continue;
                    double targetZ = fmax(1.0, fmin(4.0, (double)effs[i].intensity));
                    double z = 1.0 + (targetZ - 1.0) * p;
                    if (z > bestZ) {
                        bestZ = z;
                        bestFx = fmax(0.0, fmin(1.0, (double)effs[i].focusX));
                        bestFy = fmax(0.0, fmin(1.0, (double)effs[i].focusY));
                    }
                }
                if (bestZ > 1.001) {
                    CGFloat viewW = W / (CGFloat)bestZ;
                    CGFloat viewH = H / (CGFloat)bestZ;
                    CGFloat cx = ox + (CGFloat)bestFx * W;
                    CGFloat cy = oy + (1.0 - (CGFloat)bestFy) * H;
                    CGFloat vx = cx - viewW * 0.5;
                    CGFloat vy = cy - viewH * 0.5;
                    if (vx < ox) vx = ox;
                    if (vy < oy) vy = oy;
                    if (vx + viewW > ox + W) vx = ox + W - viewW;
                    if (vy + viewH > oy + H) vy = oy + H - viewH;
                    CGAffineTransform tf = CGAffineTransformIdentity;
                    tf = CGAffineTransformTranslate(tf, ox, oy);
                    tf = CGAffineTransformScale(tf, (CGFloat)bestZ, (CGFloat)bestZ);
                    tf = CGAffineTransformTranslate(tf, -vx, -vy);
                    img = [[img imageByApplyingTransform:tf] imageByCroppingToRect:extent];
                }

                // Pass 4: TEXT (type == 4) — rendered in unzoomed output screen coordinates
                for (int32_t i = 0; i < validEffectCount; i++) {
                    if (effs[i].type != 4) continue;
                    double p = nav_effect_progress(&effs[i], tMs);
                    if (p <= 0.001) continue;
                    if (!textsData || effs[i].textOffset < 0 || effs[i].textLength <= 0) continue;
                    if (effs[i].textOffset > (int32_t)textsData.length ||
                        effs[i].textLength > (int32_t)textsData.length - effs[i].textOffset) continue;

                    CIImage *textImg = nil;
                    NSNumber *key = @(i);
                    @synchronized (textCache) {
                        NSDictionary *cached = textCache[key];
                        if (cached &&
                            fabs([cached[@"w"] doubleValue] - (double)W) < 0.5 &&
                            fabs([cached[@"h"] doubleValue] - (double)H) < 0.5) {
                            textImg = cached[@"img"];
                        }
                    }
                    if (!textImg) {
                        NSData *slice = [textsData subdataWithRange:NSMakeRange((NSUInteger)effs[i].textOffset, (NSUInteger)effs[i].textLength)];
                        NSString *str = [[NSString alloc] initWithData:slice encoding:NSUTF8StringEncoding];
                        if (str.length > 0) {
                            textImg = nav_render_text_effect_ci(
                                str,
                                effs[i].intensity,
                                effs[i].focusX,
                                effs[i].focusY,
                                effs[i].textColorArgb,
                                effs[i].textBg != 0,
                                extent
                            );
                            if (textImg) {
                                @synchronized (textCache) {
                                    textCache[key] = @{
                                        @"w": @((double)W),
                                        @"h": @((double)H),
                                        @"img": textImg,
                                    };
                                }
                            }
                        }
                    }
                    if (!textImg) continue;
                    if (p < 0.999) {
                        CIFilter *fade = [CIFilter filterWithName:@"CIColorMatrix"
                                              withInputParameters:@{
                                                  kCIInputImageKey: textImg,
                                                  @"inputAVector": [CIVector vectorWithX:0 Y:0 Z:0 W:(CGFloat)p],
                                              }];
                        if (fade.outputImage) {
                            textImg = fade.outputImage;
                        }
                    }
                    img = [[textImg imageByCompositingOverImage:img] imageByCroppingToRect:extent];
                }

                [request finishWithImage:img context:nil];
            }];
            if (videoComp) {
                exporter.videoComposition = videoComp;
            }
        }
        (void)hasSpeedChange;

        dispatch_semaphore_t sem = dispatch_semaphore_create(0);
        [exporter exportAsynchronouslyWithCompletionHandler:^{
            dispatch_semaphore_signal(sem);
        }];
        dispatch_time_t timeout = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(300.0 * NSEC_PER_SEC));
        if (dispatch_semaphore_wait(sem, timeout) != 0) {
            [exporter cancelExport];
            [fm removeItemAtPath:outStr error:nil];
            nav_write_err(nil, "Video effects export timed out", errBuf, errBufLen);
            return -1;
        }
        if (exporter.status == AVAssetExportSessionStatusCompleted) {
            NSDictionary *attrs = [fm attributesOfItemAtPath:outStr error:nil];
            if ([attrs fileSize] > 0) {
                return 0;
            }
        }
        NSError *lastErr = exporter.error;
        [fm removeItemAtPath:outStr error:nil];
        nav_write_err(lastErr, "Video effects export failed", errBuf, errBufLen);
        return -1;
    }
}

int64_t nav_audio_open(
    const char *urlUtf8,
    int64_t *outDurationMs,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        NSURL *url = nav_url_from_utf8(urlUtf8);
        if (!url) {
            nav_write_err(nil, "Invalid audio URL", errBuf, errBufLen);
            return 0;
        }
        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:url options:nil];
        NSError *loadErr = nil;
        double timeout = [url isFileURL] ? 10.0 : 25.0;
        if (!nav_wait_asset_keys(asset, @[@"playable", @"duration", @"tracks"], timeout, &loadErr)) {
            nav_write_err(loadErr, "Timed out opening audio asset", errBuf, errBufLen);
            return 0;
        }
        NSArray<AVAssetTrack *> *audioTracks = [asset tracksWithMediaType:AVMediaTypeAudio];
        if (audioTracks.count == 0) {
            nav_write_err(nil, "Audio file has no readable audio track", errBuf, errBufLen);
            return 0;
        }

        AVPlayerItem *item = [AVPlayerItem playerItemWithAsset:asset];
        if (@available(macOS 10.12, *)) {
            item.preferredForwardBufferDuration = [url isFileURL] ? 2.0 : 8.0;
        }

        NavPlayerObj *obj = [[NavPlayerObj alloc] init];
        obj.lock = [[NSLock alloc] init];
        obj.item = item;
        obj.videoOutput = nil;
        obj.displayW = 0;
        obj.displayH = 0;
        obj.turnDegrees = 0;
        obj.targetMaxW = 0;
        obj.targetMaxH = 0;
        obj.readySem = dispatch_semaphore_create(0);

        [item addObserver:obj forKeyPath:@"status" options:NSKeyValueObservingOptionInitial | NSKeyValueObservingOptionNew context:kNavStatusContext];
        obj.statusObserved = YES;

        AVPlayer *player = [AVPlayer playerWithPlayerItem:item];
        if (@available(macOS 10.12, *)) {
            player.automaticallyWaitsToMinimizeStalling = YES;
        }
        obj.player = player;

        __weak NavPlayerObj *weakObj = obj;
        obj.endObserver = [[NSNotificationCenter defaultCenter]
            addObserverForName:AVPlayerItemDidPlayToEndTimeNotification
                        object:item
                         queue:nil
                    usingBlock:^(__unused NSNotification *note) {
            NavPlayerObj *strong = weakObj;
            if (!strong) return;
            [strong.lock lock];
            if (!strong.released && !strong.seeking) {
                strong.ended = YES;
                strong.desiredPlaying = NO;
            }
            [strong.lock unlock];
        }];

        if (item.status == AVPlayerItemStatusUnknown) {
            dispatch_time_t deadline = dispatch_time(DISPATCH_TIME_NOW, (int64_t)(timeout * NSEC_PER_SEC));
            dispatch_semaphore_wait(obj.readySem, deadline);
        }
        if (item.status != AVPlayerItemStatusReadyToPlay) {
            nav_write_err(item.error, "AVPlayerItem did not become ready", errBuf, errBufLen);
            [obj cleanup];
            return 0;
        }

        CMTime dur = item.duration;
        if (!CMTIME_IS_NUMERIC(dur)) dur = asset.duration;
        int64_t durMs = CMTIME_IS_NUMERIC(dur) ? (int64_t)llround(CMTimeGetSeconds(dur) * 1000.0) : 0;
        if (durMs < 0) durMs = 0;
        obj.durationMs = durMs;

        if (outDurationMs) *outDurationMs = obj.durationMs;
        return nav_register_player(obj);
    }
}

int32_t nav_audio_waveform(
    const char *urlUtf8,
    int32_t bucketCount,
    float *outPeaks,
    float *outRms,
    int64_t *outDurationMs,
    char *errBuf,
    int32_t errBufLen
) {
    @autoreleasepool {
        if (!urlUtf8 || bucketCount < 8 || bucketCount > 2048 || !outPeaks || !outRms) {
            nav_write_err(nil, "Invalid waveform arguments", errBuf, errBufLen);
            return -1;
        }
        NSURL *url = nav_url_from_utf8(urlUtf8);
        if (!url) {
            nav_write_err(nil, "Invalid audio URL", errBuf, errBufLen);
            return -1;
        }
        AVURLAsset *asset = [AVURLAsset URLAssetWithURL:url options:nil];
        NSError *loadErr = nil;
        if (!nav_wait_asset_keys(asset, @[@"duration", @"tracks"], 10.0, &loadErr)) {
            nav_write_err(loadErr, "Timed out loading audio metadata", errBuf, errBufLen);
            return -1;
        }
        AVAssetTrack *audioTrack = [asset tracksWithMediaType:AVMediaTypeAudio].firstObject;
        if (!audioTrack) {
            nav_write_err(nil, "No audio track found", errBuf, errBufLen);
            return -1;
        }

        CMTime dur = asset.duration;
        double durSec = CMTIME_IS_NUMERIC(dur) ? CMTimeGetSeconds(dur) : 0.0;
        if (durSec < 0.0 || !isfinite(durSec)) durSec = 0.0;
        int64_t durMs = durSec > 0.0 ? (int64_t)llround(durSec * 1000.0) : 0;

        NSError *readerErr = nil;
        AVAssetReader *reader = [AVAssetReader assetReaderWithAsset:asset error:&readerErr];
        if (!reader) {
            nav_write_err(readerErr, "Could not create AVAssetReader", errBuf, errBufLen);
            return -1;
        }

        const double targetRate = 22050.0;
        NSDictionary *outputSettings = @{
            AVFormatIDKey: @(kAudioFormatLinearPCM),
            AVSampleRateKey: @(targetRate),
            AVNumberOfChannelsKey: @1,
            AVLinearPCMBitDepthKey: @16,
            AVLinearPCMIsFloatKey: @NO,
            AVLinearPCMIsBigEndianKey: @NO,
            AVLinearPCMIsNonInterleaved: @NO,
        };
        AVAssetReaderTrackOutput *output = [AVAssetReaderTrackOutput assetReaderTrackOutputWithTrack:audioTrack outputSettings:outputSettings];
        output.alwaysCopiesSampleData = NO;
        if (![reader canAddOutput:output]) {
            nav_write_err(nil, "Cannot configure PCM audio output", errBuf, errBufLen);
            return -1;
        }
        [reader addOutput:output];
        if (![reader startReading]) {
            nav_write_err(reader.error, "Could not start reading audio samples", errBuf, errBufLen);
            return -1;
        }

        int64_t expectedSamples = durSec > 0.0 ? (int64_t)llround(durSec * targetRate) : 0;
        float *peakBucket = (float *)calloc((size_t)bucketCount, sizeof(float));
        double *sumSqBucket = (double *)calloc((size_t)bucketCount, sizeof(double));
        int64_t *countBucket = (int64_t *)calloc((size_t)bucketCount, sizeof(int64_t));
        if (!peakBucket || !sumSqBucket || !countBucket) {
            if (peakBucket) free(peakBucket);
            if (sumSqBucket) free(sumSqBucket);
            if (countBucket) free(countBucket);
            [reader cancelReading];
            return -1;
        }

        // Fallback chunked buffer when duration metadata is unknown
        size_t chunkCap = expectedSamples <= 0 ? 4096 : 0;
        size_t chunkCount = 0;
        float *chunkPeak = chunkCap > 0 ? (float *)calloc(chunkCap, sizeof(float)) : NULL;
        double *chunkSumSq = chunkCap > 0 ? (double *)calloc(chunkCap, sizeof(double)) : NULL;
        int64_t *chunkSamples = chunkCap > 0 ? (int64_t *)calloc(chunkCap, sizeof(int64_t)) : NULL;
        const int64_t chunkSize = 512;

        int64_t sampleIdx = 0;
        while (reader.status == AVAssetReaderStatusReading) {
            @autoreleasepool {
                CMSampleBufferRef sbuf = [output copyNextSampleBuffer];
                if (!sbuf) break;
                CMBlockBufferRef blockBuf = CMSampleBufferGetDataBuffer(sbuf);
                if (blockBuf) {
                    size_t dataLen = CMBlockBufferGetDataLength(blockBuf);
                    if (dataLen >= sizeof(int16_t)) {
                        char *ptr = NULL;
                        size_t lenAtOffset = 0;
                        OSStatus st = CMBlockBufferGetDataPointer(blockBuf, 0, &lenAtOffset, NULL, &ptr);
                        uint8_t *heapCopy = NULL;
                        const int16_t *pcm = NULL;
                        if (st == kCMBlockBufferNoErr && lenAtOffset >= dataLen && ptr != NULL) {
                            pcm = (const int16_t *)ptr;
                        } else {
                            heapCopy = (uint8_t *)malloc(dataLen);
                            if (heapCopy && CMBlockBufferCopyDataBytes(blockBuf, 0, dataLen, heapCopy) == kCMBlockBufferNoErr) {
                                pcm = (const int16_t *)heapCopy;
                            }
                        }
                        if (pcm) {
                            size_t n = dataLen / sizeof(int16_t);
                            for (size_t i = 0; i < n; i++) {
                                int32_t s = pcm[i];
                                float v = (float)(s < 0 ? -s : s) / 32768.0f;
                                if (v > 1.0f) v = 1.0f;
                                if (expectedSamples > 0) {
                                    int32_t b = (int32_t)((sampleIdx * (int64_t)bucketCount) / expectedSamples);
                                    if (b < 0) b = 0;
                                    if (b >= bucketCount) b = bucketCount - 1;
                                    if (v > peakBucket[b]) peakBucket[b] = v;
                                    sumSqBucket[b] += (double)v * (double)v;
                                    countBucket[b] += 1;
                                } else if (chunkPeak && chunkSumSq && chunkSamples) {
                                    size_t c = (size_t)(sampleIdx / chunkSize);
                                    if (c >= chunkCap) {
                                        size_t nextCap = chunkCap * 2;
                                        float *np = (float *)realloc(chunkPeak, nextCap * sizeof(float));
                                        double *ns = (double *)realloc(chunkSumSq, nextCap * sizeof(double));
                                        int64_t *nc = (int64_t *)realloc(chunkSamples, nextCap * sizeof(int64_t));
                                        if (np && ns && nc) {
                                            memset(np + chunkCap, 0, (nextCap - chunkCap) * sizeof(float));
                                            memset(ns + chunkCap, 0, (nextCap - chunkCap) * sizeof(double));
                                            memset(nc + chunkCap, 0, (nextCap - chunkCap) * sizeof(int64_t));
                                            chunkPeak = np;
                                            chunkSumSq = ns;
                                            chunkSamples = nc;
                                            chunkCap = nextCap;
                                        }
                                    }
                                    if (c < chunkCap) {
                                        if (v > chunkPeak[c]) chunkPeak[c] = v;
                                        chunkSumSq[c] += (double)v * (double)v;
                                        chunkSamples[c] += 1;
                                        if (c + 1 > chunkCount) chunkCount = c + 1;
                                    }
                                }
                                sampleIdx += 1;
                            }
                        }
                        if (heapCopy) free(heapCopy);
                    }
                }
                CFRelease(sbuf);
            }
        }

        if (expectedSamples <= 0 && chunkCount > 0 && chunkPeak && chunkSumSq && chunkSamples) {
            for (size_t c = 0; c < chunkCount; c++) {
                int32_t b = (int32_t)((c * (size_t)bucketCount) / chunkCount);
                if (b >= bucketCount) b = bucketCount - 1;
                if (chunkPeak[c] > peakBucket[b]) peakBucket[b] = chunkPeak[c];
                sumSqBucket[b] += chunkSumSq[c];
                countBucket[b] += chunkSamples[c];
            }
            if (durMs <= 0 && sampleIdx > 0) {
                durMs = (int64_t)llround(((double)sampleIdx / targetRate) * 1000.0);
            }
        }
        if (chunkPeak) free(chunkPeak);
        if (chunkSumSq) free(chunkSumSq);
        if (chunkSamples) free(chunkSamples);

        if (sampleIdx == 0 && reader.status == AVAssetReaderStatusFailed) {
            nav_write_err(reader.error, "Failed reading audio waveform", errBuf, errBufLen);
            free(peakBucket);
            free(sumSqBucket);
            free(countBucket);
            return -1;
        }

        float maxPeak = 0.0f;
        for (int32_t b = 0; b < bucketCount; b++) {
            float p = peakBucket[b];
            if (p > maxPeak) maxPeak = p;
        }
        float scale = (maxPeak > 0.02f && maxPeak < 0.85f) ? fminf(1.0f / maxPeak, 3.0f) : 1.0f;
        for (int32_t b = 0; b < bucketCount; b++) {
            float p = peakBucket[b] * scale;
            if (p > 1.0f) p = 1.0f;
            if (p < 0.0f) p = 0.0f;
            float r = 0.0f;
            if (countBucket[b] > 0) {
                r = (float)sqrt(sumSqBucket[b] / (double)countBucket[b]) * scale;
            }
            if (r > p) r = p;
            if (r < 0.0f) r = 0.0f;
            outPeaks[b] = p;
            outRms[b] = r;
        }

        free(peakBucket);
        free(sumSqBucket);
        free(countBucket);
        if (outDurationMs) *outDurationMs = durMs;
        return 0;
    }
}

#pragma clang diagnostic pop
