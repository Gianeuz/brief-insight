use jni::objects::{JLongArray, JObject};
use jni::sys::jintArray;
use jni::JNIEnv;
use std::ptr;

// Keep the input order for latest BPM. Unusual values go to Kotlin's general path.
fn summarize(samples: &[i64]) -> Option<[i32; 5]> {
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

#[no_mangle]
pub extern "system" fn Java_com_kakao_taxi_data_repository_HeartRateStats_nativeSummary(
    env: JNIEnv,
    _this: JObject,
    input: JLongArray,
) -> jintArray {
    let result = (|| {
        let len = env.get_array_length(&input).ok()?;
        let mut samples = vec![0; len as usize];
        env.get_long_array_region(&input, 0, &mut samples).ok()?;
        let stats = summarize(&samples)?;
        let output = env.new_int_array(stats.len() as i32).ok()?;
        env.set_int_array_region(&output, 0, &stats).ok()?;
        Some(output.into_raw())
    })();
    result.unwrap_or(ptr::null_mut())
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
