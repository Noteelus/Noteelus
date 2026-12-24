#!/usr/bin/env python3
"""What the app's main thread did during a Time Profiler recording of the iPad app.

    xcrun xctrace export --input run.trace \\
        --xpath '/trace-toc/run[@number="1"]/data/table[@schema="time-profile"][1]' > run.xml
    tools/ios/trace-report.py run.xml              # one line per burst of work
    tools/ios/trace-report.py run.xml 34.5 36.5    # who had text built between these seconds

A burst is a run of 100 ms slices in which the main thread worked 12 ms or more: a change of view,
a drag, a scroll. For each: how long it lasted, how busy the thread was, the longest stretch it ran
without a pause and the frames that stretch cost at 60 Hz, then what the work was. The profiler
takes one sample a millisecond, so a count of samples reads as milliseconds.
"""
import collections
import sys
import xml.etree.ElementTree as ET

SLICE = 0.1          # seconds
BUSY_SLICE = 12      # samples in a slice for it to count as work
FRAME = 16.7         # ms, a frame at 60 Hz


def main_thread_samples(path):
    root = ET.parse(path).getroot()
    ids = {e.attrib['id']: e for e in root.iter() if 'id' in e.attrib}

    def resolved(e):
        return ids[e.attrib['ref']] if e is not None and 'ref' in e.attrib else e

    rows = []
    for row in root.iter('row'):
        time = resolved(row.find('sample-time'))
        thread = resolved(row.find('thread'))
        if time is None or thread is None or 'Main Thread' not in thread.attrib.get('fmt', ''):
            continue
        backtrace = resolved(row.find('tagged-backtrace'))
        frames = [resolved(f).attrib.get('name', '?') for f in backtrace.findall('frame')] if backtrace is not None else []
        rows.append((int(time.text) / 1e9, frames))
    rows.sort(key=lambda r: r[0])
    return rows


def kind(frames):
    s = ' '.join(frames)
    editor = 'CoreTextField' in s or 'TextFieldWithLineCount' in s or 'feature.editor.items' in s
    if 'AccessibilityMediator' in s: return 'screen reader sync'
    if 'ExceptionObjHolder::Throw' in s or '_Unwind_RaiseException' in s: return 'exceptions thrown'
    if 'ParagraphBuilder#build' in s: return 'text rebuilt, editor' if editor else 'text rebuilt, note'
    if 'ParagraphLayouter#layoutParagraph' in s or 'Paragraph#layout' in s or 'MultiParagraph#<init>' in s or 'ParagraphIntrinsics' in s: return 'text laid out'
    if 'SkiaParagraph#paint' in s or 'MultiParagraph#paint' in s: return 'text painted'
    if 'composeInitial' in s: return 'composed anew'
    if 'performRecompose' in s or 'recompose' in s.lower(): return 'recomposed'
    if 'measureAndLayout' in s: return 'measured'
    if '#draw' in s or 'drawscope' in s.lower() or 'RenderNode' in s or 'render' in s: return 'drawn'
    if 'kfun:' in s: return 'other kotlin'
    return 'system'


def bursts_of(rows):
    per_slice = collections.Counter(int(t / SLICE) for t, _ in rows)
    bursts, current, gap = [], None, 0
    for i in range(0, max(per_slice) + 3 if per_slice else 0):
        if per_slice.get(i, 0) >= BUSY_SLICE:
            current = [i, i] if current is None else [current[0], i]
            gap = 0
        elif current is not None:
            gap += 1
            if gap >= 2:
                bursts.append(tuple(current))
                current, gap = None, 0
    return bursts, per_slice


def stretches_of(rows):
    """The spans the main thread ran without a pause: samples at most 1.6 ms apart."""
    stretches, start, previous = [], None, None
    for t, _ in rows:
        ms = t * 1000
        if start is None:
            start = ms
        elif ms - previous > 1.6:
            stretches.append((start, previous - start + 1))
            start = ms
        previous = ms
    if start is not None:
        stretches.append((start, previous - start + 1))
    return stretches


def report(rows):
    bursts, per_slice = bursts_of(rows)
    stretches = stretches_of(rows)
    for n, (a, z) in enumerate(bursts):
        lo, hi = a * SLICE, (z + 1) * SLICE
        inside = [frames for t, frames in rows if lo <= t < hi]
        long = [d for s, d in stretches if lo * 1000 <= s < hi * 1000]
        lost = sum(int(d // FRAME) for d in long if d > FRAME)
        duration = round((hi - lo) * 1000)
        kinds = collections.Counter(kind(frames) for frames in inside)
        print(f'#{n + 1:2d} at {lo:5.1f} s  {duration:5d} ms  busy {100 * len(inside) // duration:3d} %'
              f'  longest stretch {max(long) if long else 0:4.0f} ms  frames lost about {lost:3d} of {round(duration / FRAME):3d}   '
              + ', '.join(f'{k} {v}' for k, v in kinds.most_common(6)))


def text_builds(rows, start, end):
    """Who had a paragraph of text built: the field or a text, and on which occasion."""
    occasions = [('first paint', 'SkiaParagraph#paint'), ('new text', 'MultiParagraphIntrinsics#<init>'),
                 ('new width', 'MultiParagraph#<init>'), ('measurer', 'TextMeasurer')]
    owners = [('field', 'CoreTextField'), ('field', 'TextFieldDrawNode'), ('text', 'TextAnnotatedStringNode'),
              ('text', 'TextStringSimpleNode'), ('text', 'ParagraphLayoutCache')]
    ms, frames_with = collections.Counter(), collections.defaultdict(set)
    for t, frames in rows:
        if not start <= t < end or not any('ParagraphBuilder#build' in f for f in frames):
            continue
        occasion = next((k for k, s in occasions if any(s in f for f in frames)), '?')
        owner = next((k for k, s in owners if any(s in f for f in frames)), '?')
        ms[(owner, occasion)] += 1
        frames_with[(owner, occasion)].add(int(t * 60))
    print(f'text built: {sum(ms.values())} ms in {round((end - start) * 60)} frames')
    for key, value in ms.most_common():
        print(f'  {value:5d} ms  {key[0]:6s} {key[1]:12s} in {len(frames_with[key]):3d} frames')


if __name__ == '__main__':
    if len(sys.argv) not in (2, 4):
        sys.exit(__doc__)
    samples = main_thread_samples(sys.argv[1])
    if len(sys.argv) == 4:
        text_builds(samples, float(sys.argv[2]), float(sys.argv[3]))
    else:
        report(samples)
