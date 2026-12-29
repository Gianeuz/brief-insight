// Keep the input order for latest BPM. Unusual values go to Kotlin's general path.
pub(crate) fn summarize(samples: &[i64]) -> Option<[i32; 5]> {
    let latest = *samples.last()?;
    let mut counts = [0usize; 256];
    let mut sum = 0i64;
    for &value in samples {
        *counts.get_mut(usize::try_from(value).ok()?)? += 1;
        sum += value;
    }
    let mut rank = samples.len() / 10;
    let resting = counts.iter().position(|&count| {
        if rank < count {
            return true;
        }
        rank -= count;
        false
    })?;
    let min = counts.iter().position(|&n| n != 0)?;
    let max = counts.iter().rposition(|&n| n != 0)?;
    Some([
        resting as i32,
        max as i32,
        min as i32,
        latest as i32,
        (sum / samples.len() as i64) as i32,
    ])
}

#[test]
fn summary_preserves_order_and_rank() {
    assert_eq!(summarize(&[]), None);
    assert_eq!(summarize(&[256]), None);
    assert_eq!(summarize(&[-1]), None);
    assert_eq!(summarize(&[78]), Some([78; 5]));
    assert_eq!(
        summarize(&[90, 50, 60, 60, 60, 60, 60, 60, 60, 70]),
        Some([60, 90, 50, 70, 63])
    );
}
